package com.github.lrsegura.hybridworkcalendar.config;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.github.lrsegura.hybridworkcalendar.config.ConfigLoadResult.StoredPreferences;
import com.github.lrsegura.hybridworkcalendar.domain.ScheduleType;
import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.FileProblems;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * File-based tests. Every test works in its own temporary directory, never in the real home.
 */
class ApplicationConfigStoreTest {

    private static final String NO_CYCLE_CONTENT =
            "schemaVersion=2\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\ntheme=LIGHT\n";
    private static final LocalDate WEEK_OF_DECEMBER_13 = LocalDate.of(2026, 12, 13);

    @TempDir
    Path temporaryDirectory;

    /** A warning in English, as the tests compare it. */
    private static String english(Optional<LocalizedMessage> warning) {
        return Messages.english().render(warning.orElseThrow());
    }

    /** What a file problem says in English. */
    private static String describe(IOException failure) {
        return Messages.english().render(FileProblems.describe(failure));
    }

    private Path configFile() {
        return temporaryDirectory.resolve(".hybrid-work-calendar").resolve("config.properties");
    }

    private ApplicationConfigStore store() {
        return new ApplicationConfigStore(configFile());
    }

    private void writeConfig(String content) throws IOException {
        Files.createDirectories(configFile().getParent());
        Files.writeString(configFile(), content, StandardCharsets.ISO_8859_1);
    }

    private List<Path> filesInConfigDirectory() throws IOException {
        try (Stream<Path> files = Files.list(configFile().getParent())) {
            return files.map(Path::getFileName).toList();
        }
    }

    @Test
    @DisplayName("The default file is ~/.hybrid-work-calendar/config.properties")
    void defaultLocationIsUnderUserHome() {
        Path expected = Path.of(System.getProperty("user.home"), ".hybrid-work-calendar", "config.properties");
        assertEquals(expected, ApplicationConfigStore.defaultConfigFile());
    }

    @Nested
    @DisplayName("First start")
    class FirstStart {

        @Test
        @DisplayName("T26 creates the directory and the initial file without a cycle")
        void createsInitialFile() throws IOException {
            assertFalse(Files.exists(configFile().getParent()));

            ConfigLoadResult result = store().load();

            assertAll(
                    () -> assertEquals(ConfigLoadResult.Status.CREATED, result.status()),
                    () -> assertTrue(result.schedule().isEmpty()),
                    () -> assertTrue(result.warning().isEmpty()),
                    () -> assertEquals(NO_CYCLE_CONTENT + "language=ENGLISH\n", Files.readString(configFile())),
                    () -> assertEquals(List.of(Path.of("config.properties")), filesInConfigDirectory()));
        }

        @Test
        @DisplayName("T26 the second start reads the created file as having no cycle")
        void secondStartHasNoCycle() {
            store().load();
            assertEquals(ConfigLoadResult.Status.NO_CYCLE, store().load().status());
        }

        @Test
        @DisplayName("T26 a file that cannot be created is reported, and the application can still open")
        void reportsCreationFailure() throws IOException {
            // The parent of the configuration directory is a regular file, so it cannot be created.
            Path blocker = temporaryDirectory.resolve("blocker");
            Files.writeString(blocker, "not a directory");
            ApplicationConfigStore store = new ApplicationConfigStore(blocker.resolve("config.properties"));

            ConfigLoadResult result = store.load();

            assertAll(
                    () -> assertEquals(ConfigLoadResult.Status.UNAVAILABLE, result.status()),
                    () -> assertTrue(english(result.warning()).startsWith("Could not create the configuration file")),
                    () -> assertEquals("not a directory", Files.readString(blocker)));
        }
    }

    @Nested
    @DisplayName("Save and load")
    class SaveAndLoad {

        @Test
        @DisplayName("T27 a saved 3x1 cycle is restored by a new instance")
        void restoresThreeByOne() throws IOException {
            WorkSchedule schedule = new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1);
            store().saveSchedule(schedule);

            ConfigLoadResult result = new ApplicationConfigStore(configFile()).load();

            WorkSchedule restored = result.schedule().orElseThrow();
            assertAll(
                    () -> assertEquals(ConfigLoadResult.Status.RESTORED, result.status()),
                    () -> assertEquals(schedule, restored),
                    () -> assertEquals(WorkMode.ON_SITE, restored.getWorkMode(LocalDate.of(2026, 12, 14))),
                    () -> assertEquals(WorkMode.REMOTE, restored.getWorkMode(LocalDate.of(2026, 12, 21))),
                    () -> assertEquals("schemaVersion=2\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\n"
                            + "referenceWeekStart=2026-12-13\ntheme=LIGHT\n", Files.readString(configFile())));
        }

        @Test
        @DisplayName("T27 a saved 2x2 cycle is restored with the same classification")
        void restoresTwoByTwo() throws IOException {
            WorkSchedule schedule = new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2);
            store().saveSchedule(schedule);

            WorkSchedule restored = new ApplicationConfigStore(configFile()).load().schedule().orElseThrow();

            assertEquals(schedule, restored);
            for (int day = -400; day <= 400; day++) {
                LocalDate date = WEEK_OF_DECEMBER_13.plusDays(day);
                assertEquals(schedule.getWorkMode(date), restored.getWorkMode(date), date::toString);
            }
        }

        @Test
        @DisplayName("Saving again replaces the previous cycle and leaves no temporary files")
        void savingReplacesFileWithoutLeftovers() throws IOException {
            ApplicationConfigStore store = store();
            store.saveSchedule(new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1));
            store.saveSchedule(new WorkSchedule(LocalDate.of(2027, 1, 3), 52, 52));

            assertAll(
                    () -> assertEquals(new WorkSchedule(LocalDate.of(2027, 1, 3), 52, 52),
                            store.load().schedule().orElseThrow()),
                    () -> assertEquals(List.of(Path.of("config.properties")), filesInConfigDirectory()));
        }

        @Test
        @DisplayName("T29 a reset file holds 3x1 without a reference and restores no cycle")
        void resetRemovesCycle() throws IOException {
            store().saveSchedule(new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2));
            store().saveWithoutCycle();

            ConfigLoadResult result = new ApplicationConfigStore(configFile()).load();

            assertAll(
                    () -> assertEquals(ConfigLoadResult.Status.NO_CYCLE, result.status()),
                    () -> assertTrue(result.schedule().isEmpty()),
                    () -> assertEquals(NO_CYCLE_CONTENT, Files.readString(configFile())));
        }

        @Test
        @DisplayName("Hand-edited files with comments, spaces and CRLF line endings are accepted")
        void acceptsHandEditedFile() throws IOException {
            writeConfig("# edited by hand\r\nschemaVersion = 1\r\nremoteWeeks = 2 \r\nonSiteWeeks=2\r\n"
                    + "referenceWeekStart=2026-12-13\r\n");
            assertEquals(new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2), store().load().schedule().orElseThrow());
        }

        @Test
        @DisplayName("Loading a valid file never rewrites it")
        void loadingDoesNotRewrite() throws IOException {
            String content = "remoteWeeks=2\nschemaVersion=1\nonSiteWeeks=2\nreferenceWeekStart=2026-12-13\n";
            writeConfig(content);
            store().load();
            assertEquals(content, Files.readString(configFile()));
        }
    }

    @Nested
    @DisplayName("Invalid files (T28)")
    class InvalidFiles {

        @ParameterizedTest(name = "T28 \"{0}\" is reported and left unchanged")
        @ValueSource(strings = {
                "",
                "garbage without separators",
                "schemaVersion=2\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\n",
                "schemaVersion=3\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\n",
                "schemaVersion=one\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\n",
                "remoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\n",
                "schemaVersion=1\nonSiteWeeks=1\nreferenceWeekStart=\n",
                "schemaVersion=1\nremoteWeeks=3\nreferenceWeekStart=\n",
                "schemaVersion=1\nremoteWeeks=3\nonSiteWeeks=1\n",
                "schemaVersion=1\nremoteWeeks=0\nonSiteWeeks=1\nreferenceWeekStart=\n",
                "schemaVersion=1\nremoteWeeks=53\nonSiteWeeks=1\nreferenceWeekStart=2026-12-13\n",
                "schemaVersion=1\nremoteWeeks=-1\nonSiteWeeks=1\nreferenceWeekStart=2026-12-13\n",
                "schemaVersion=1\nremoteWeeks=3\nonSiteWeeks=abc\nreferenceWeekStart=2026-12-13\n",
                "schemaVersion=1\nremoteWeeks=2.5\nonSiteWeeks=1\nreferenceWeekStart=2026-12-13\n",
                "schemaVersion=1\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=2026-12-14\n",
                "schemaVersion=1\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=2026-02-30\n",
                "schemaVersion=1\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=13/12/2026\n",
                "schemaVersion=1\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=2026-12-13T00:00\n",
                "schemaVersion=1\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\\u00ZZ\n"
        })
        void reportsInvalidContentWithoutChangingIt(String content) throws IOException {
            writeConfig(content);
            byte[] before = Files.readAllBytes(configFile());

            ConfigLoadResult result = store().load();

            assertAll(
                    () -> assertEquals(ConfigLoadResult.Status.INVALID, result.status()),
                    () -> assertTrue(result.schedule().isEmpty()),
                    () -> assertTrue(english(result.warning()).contains("cannot be used")),
                    () -> assertTrue(english(result.warning()).endsWith(
                            "Starting without a cycle; the file was not changed.")),
                    () -> assertArrayEquals(before, Files.readAllBytes(configFile())),
                    () -> assertEquals(List.of(Path.of("config.properties")), filesInConfigDirectory()));
        }

        @Test
        @DisplayName("T28 binary content is reported and left unchanged")
        void reportsBinaryContent() throws IOException {
            Files.createDirectories(configFile().getParent());
            byte[] binary = {(byte) 0xFF, (byte) 0xFE, 0x00, 0x01, (byte) 0x80, 0x0A};
            Files.write(configFile(), binary);

            assertAll(
                    () -> assertEquals(ConfigLoadResult.Status.INVALID, store().load().status()),
                    () -> assertArrayEquals(binary, Files.readAllBytes(configFile())));
        }

        @Test
        @DisplayName("T28 warnings name the problem in English")
        void warningsExplainTheProblem() throws IOException {
            writeConfig("schemaVersion=3\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\n");
            assertTrue(english(store().load().warning()).contains("unknown schemaVersion '3'"));

            writeConfig("schemaVersion=1\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=2026-12-14\n");
            assertTrue(english(store().load().warning())
                    .contains("'referenceWeekStart' must be a Sunday, but was 2026-12-14 (MONDAY)"));

            writeConfig("schemaVersion=1\nremoteWeeks=60\nonSiteWeeks=1\nreferenceWeekStart=\n");
            assertTrue(english(store().load().warning())
                    .contains("'remoteWeeks' must be a whole number between 1 and 52, but was '60'"));
        }

        @Test
        @DisplayName("T28 an explicit save replaces an invalid file")
        void explicitSaveReplacesInvalidFile() throws IOException {
            writeConfig("schemaVersion=99\n");
            store().saveSchedule(new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1));
            assertEquals(ConfigLoadResult.Status.RESTORED, store().load().status());
        }

        @Test
        @DisplayName("A configuration path that is a directory is reported as unavailable")
        void directoryInsteadOfFile() throws IOException {
            Files.createDirectories(configFile());
            ConfigLoadResult result = store().load();
            assertAll(
                    () -> assertEquals(ConfigLoadResult.Status.UNAVAILABLE, result.status()),
                    () -> assertTrue(english(result.warning()).startsWith("Could not read the configuration file")),
                    () -> assertTrue(Files.isDirectory(configFile())));
        }
    }

    @Nested
    @DisplayName("Write errors (T30)")
    class WriteErrors {

        @Test
        @DisplayName("T30 a failed save throws, keeps nothing half-written and leaves no temporary files")
        void failedSaveThrowsAndCleansUp() throws IOException {
            // A non-empty directory at the target path cannot be replaced by the move.
            Files.createDirectories(configFile());
            Files.writeString(configFile().resolve("keep"), "content");

            IOException failure = assertThrows(IOException.class,
                    () -> store().saveSchedule(new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1)));
            assertThrows(IOException.class, () -> store().saveWithoutCycle());
            // The error names the configuration file, not the internal temporary file.
            String description = describe(failure);
            assertTrue(description.endsWith(configFile().toString()), description);

            assertAll(
                    () -> assertEquals(List.of(Path.of("config.properties")), filesInConfigDirectory()),
                    () -> assertEquals("content", Files.readString(configFile().resolve("keep"))));
        }

        @Test
        @DisplayName("T30 a failed save leaves the previous valid file intact")
        void failedSaveKeepsPreviousFile() throws IOException {
            assumeTrue(Files.getFileStore(temporaryDirectory).supportsFileAttributeView("posix"),
                    "Requires POSIX permissions");
            WorkSchedule previous = new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1);
            store().saveSchedule(previous);
            byte[] before = Files.readAllBytes(configFile());

            Path directory = configFile().getParent();
            Files.setPosixFilePermissions(directory, PosixFilePermissions.fromString("r-x------"));
            try {
                assumeFalse(Files.isWritable(directory), "Permissions are not enforced (running as root?)");
                IOException failure = assertThrows(IOException.class,
                        () -> store().saveSchedule(new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2)));
                assertTrue(describe(failure).startsWith("permission denied"),
                        () -> describe(failure));
                assertThrows(IOException.class, () -> store().saveWithoutCycle());
            } finally {
                Files.setPosixFilePermissions(directory, PosixFilePermissions.fromString("rwx------"));
            }

            assertAll(
                    () -> assertArrayEquals(before, Files.readAllBytes(configFile())),
                    () -> assertEquals(previous, store().load().schedule().orElseThrow()),
                    () -> assertEquals(List.of(Path.of("config.properties")), filesInConfigDirectory()));
        }

        @Test
        @DisplayName("An unreadable file is reported as unavailable and left untouched")
        void unreadableFile() throws IOException {
            assumeTrue(Files.getFileStore(temporaryDirectory).supportsFileAttributeView("posix"),
                    "Requires POSIX permissions");
            writeConfig(NO_CYCLE_CONTENT);
            Files.setPosixFilePermissions(configFile(), PosixFilePermissions.fromString("-w-------"));
            try {
                assumeFalse(Files.isReadable(configFile()), "Permissions are not enforced (running as root?)");
                ConfigLoadResult result = store().load();
                assertAll(
                        () -> assertEquals(ConfigLoadResult.Status.UNAVAILABLE, result.status()),
                        () -> assertTrue(english(result.warning()).contains("permission denied")));
            } finally {
                Files.setPosixFilePermissions(configFile(), PosixFilePermissions.fromString("rw-------"));
            }
            assertEquals(NO_CYCLE_CONTENT, Files.readString(configFile()));
        }
    }

    @Test
    @DisplayName("Load results enforce their invariants")
    void loadResultInvariants() {
        WorkSchedule schedule = new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1);
        Optional<ThemePreference> dark = Optional.of(ThemePreference.DARK);
        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> new ConfigLoadResult(
                        ConfigLoadResult.Status.NO_CYCLE, Optional.of(schedule), Optional.empty(), dark, Optional.empty(), Optional.empty(), Optional.empty())),
                () -> assertThrows(IllegalArgumentException.class, () -> new ConfigLoadResult(
                        ConfigLoadResult.Status.INVALID, Optional.empty(), Optional.empty(), dark, Optional.empty(), Optional.empty(), Optional.empty())),
                () -> assertThrows(IllegalArgumentException.class, () -> new ConfigLoadResult(
                        ConfigLoadResult.Status.NO_CYCLE, Optional.empty(), Optional.empty(), dark,
                        Optional.of(LocalizedMessage.of("status.restored")), Optional.empty(), Optional.empty())),
                () -> assertThrows(IllegalArgumentException.class, () -> new ConfigLoadResult(
                        ConfigLoadResult.Status.UNAVAILABLE, Optional.empty(), Optional.of(LocalizedMessage.of("status.restored")), dark, Optional.empty(), Optional.empty(), Optional.empty())),
                () -> assertEquals(schedule, ConfigLoadResult.restored(schedule, StoredPreferences.of(ThemePreference.DARK, ApplicationLanguage.ENGLISH))
                        .schedule().orElseThrow()),
                () -> assertEquals(ThemePreference.DARK, ConfigLoadResult.noCycle(StoredPreferences.of(ThemePreference.DARK, ApplicationLanguage.ENGLISH))
                        .startupTheme()),
                () -> assertEquals(ThemePreference.LIGHT, ConfigLoadResult.unavailable(LocalizedMessage.of("status.restored")).startupTheme()));
    }

    @Nested
    @DisplayName("Theme preference")
    class Theme {

        private static final String DARK_CYCLE_CONTENT = "schemaVersion=2\nscheduleType=WEEKLY\nremoteWeeks=3\n"
                + "onSiteWeeks=1\nreferenceWeekStart=2026-12-13\ntheme=DARK\n";

        @Test
        @DisplayName("The first start creates the file with the Light theme")
        void firstStartSavesLight() throws IOException {
            ConfigLoadResult result = store().load();
            assertAll(
                    () -> assertEquals(Optional.of(ThemePreference.LIGHT), result.theme()),
                    () -> assertTrue(result.themeWarning().isEmpty()),
                    () -> assertEquals(NO_CYCLE_CONTENT + "language=ENGLISH\n", Files.readString(configFile())));
        }

        @Test
        @DisplayName("A file written before the theme existed is read as Light, keeps its cycle and is not rewritten")
        void olderFileIsLight() throws IOException {
            String older = "schemaVersion=1\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=2026-12-13\n";
            writeConfig(older);
            ConfigLoadResult result = store().load();
            assertAll(
                    () -> assertEquals(ConfigLoadResult.Status.RESTORED, result.status()),
                    () -> assertEquals(new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1), result.schedule().orElseThrow()),
                    () -> assertEquals(Optional.of(ThemePreference.LIGHT), result.theme()),
                    () -> assertTrue(result.themeWarning().isEmpty(), "a missing theme is not an error"),
                    () -> assertEquals(older, Files.readString(configFile())));
        }

        @ParameterizedTest(name = "{0} is saved and read back")
        @EnumSource(ThemePreference.class)
        void savesAndReadsEveryTheme(ThemePreference theme) throws IOException {
            store().load();
            store().saveTheme(theme);
            assertAll(
                    () -> assertEquals("schemaVersion=2\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\n"
                            + "referenceWeekStart=\ntheme=" + theme.name() + "\nlanguage=ENGLISH\n", Files.readString(configFile())),
                    () -> assertEquals(Optional.of(theme), store().load().theme()),
                    () -> assertEquals(theme, new ApplicationConfigStore(configFile()).load().startupTheme()));
        }

        @ParameterizedTest(name = "theme \"{0}\" starts with Light and keeps the valid cycle")
        @ValueSource(strings = {"UNKNOWN", "dark", "Dark", "", "DARK2", "\\u0000"})
        void invalidThemeKeepsCycle(String value) throws IOException {
            String content = "schemaVersion=1\nremoteWeeks=2\nonSiteWeeks=2\nreferenceWeekStart=2026-12-13\ntheme="
                    + value + "\n";
            writeConfig(content);
            ConfigLoadResult result = store().load();
            assertAll(
                    () -> assertEquals(ConfigLoadResult.Status.RESTORED, result.status()),
                    () -> assertEquals(new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2), result.schedule().orElseThrow()),
                    () -> assertTrue(result.theme().isEmpty()),
                    () -> assertEquals(ThemePreference.LIGHT, result.startupTheme()),
                    () -> assertTrue(english(result.themeWarning()).contains("unknown theme"),
                            () -> english(result.themeWarning())),
                    () -> assertTrue(english(result.themeWarning()).endsWith("The file was not changed.")),
                    () -> assertEquals(content, Files.readString(configFile(), StandardCharsets.ISO_8859_1)));
        }

        @Test
        @DisplayName("A valid theme is restored even when the cycle is invalid")
        void validThemeWithInvalidCycle() throws IOException {
            writeConfig("schemaVersion=1\nremoteWeeks=x\nonSiteWeeks=1\nreferenceWeekStart=\ntheme=DARK\n");
            ConfigLoadResult result = store().load();
            assertAll(
                    () -> assertEquals(ConfigLoadResult.Status.INVALID, result.status()),
                    () -> assertTrue(english(result.warning()).contains("remoteWeeks")),
                    () -> assertEquals(Optional.of(ThemePreference.DARK), result.theme()),
                    () -> assertTrue(result.themeWarning().isEmpty()));
        }

        @ParameterizedTest(name = "\"{0}\" is not trusted for the theme")
        @ValueSource(strings = {
                "schemaVersion=3\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\ntheme=DARK\n",
                "remoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\ntheme=DARK\n",
                "theme=DARK\nreferenceWeekStart=\\u00ZZ\n"})
        void unusableFileStartsWithLight(String content) throws IOException {
            writeConfig(content);
            ConfigLoadResult result = store().load();
            assertAll(
                    () -> assertEquals(ConfigLoadResult.Status.INVALID, result.status()),
                    () -> assertEquals(ThemePreference.LIGHT, result.startupTheme()),
                    () -> assertTrue(result.theme().isEmpty()));
        }

        @Test
        @DisplayName("Saving the theme keeps the saved cycle")
        void themeSaveKeepsCycle() throws IOException {
            store().load();
            store().saveSchedule(new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1));
            store().saveTheme(ThemePreference.DARK);
            ConfigLoadResult result = store().load();
            assertAll(
                    () -> assertEquals(DARK_CYCLE_CONTENT + "language=ENGLISH\n", Files.readString(configFile())),
                    () -> assertEquals(new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1), result.schedule().orElseThrow()),
                    () -> assertEquals(Optional.of(ThemePreference.DARK), result.theme()));
        }

        @Test
        @DisplayName("Saving the theme keeps invalid cycle values exactly as they are")
        void themeSaveKeepsInvalidCycle() throws IOException {
            writeConfig("# edited by hand\nschemaVersion=1\nremoteWeeks = abc  \nonSiteWeeks=1\nreferenceWeekStart=2026-12-14\n"
                    + "note=caf\\u00E9 = 1: #2 \\\\ end\n");
            ConfigLoadResult before = store().load();
            store().saveTheme(ThemePreference.DARK);

            Properties saved = new Properties();
            try (var input = Files.newInputStream(configFile())) {
                saved.load(input);
            }
            ConfigLoadResult after = store().load();
            assertAll(
                    () -> assertEquals("abc  ", saved.getProperty("remoteWeeks"), "not replaced by a default"),
                    () -> assertEquals("2026-12-14", saved.getProperty("referenceWeekStart")),
                    () -> assertEquals("caf\u00E9 = 1: #2 \\ end", saved.getProperty("note"), "other entries are kept"),
                    () -> assertEquals("DARK", saved.getProperty("theme")),
                    () -> assertEquals(before.warning(), after.warning(), "the cycle is as invalid as before"),
                    () -> assertEquals(ConfigLoadResult.Status.INVALID, after.status()),
                    () -> assertEquals(Optional.of(ThemePreference.DARK), after.theme()),
                    () -> assertEquals(List.of(Path.of("config.properties")), filesInConfigDirectory()));
        }

        @Test
        @DisplayName("Generate keeps the saved theme")
        void scheduleSaveKeepsTheme() throws IOException {
            store().load();
            store().saveTheme(ThemePreference.DARK);
            ThemePreference kept = store().saveSchedule(new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1)).theme();
            assertAll(
                    () -> assertEquals(ThemePreference.DARK, kept),
                    () -> assertEquals(DARK_CYCLE_CONTENT + "language=ENGLISH\n", Files.readString(configFile())));
        }

        @Test
        @DisplayName("Reset keeps the saved theme")
        void resetKeepsTheme() throws IOException {
            writeConfig(DARK_CYCLE_CONTENT);
            ThemePreference kept = store().saveWithoutCycle().theme();
            assertAll(
                    () -> assertEquals(ThemePreference.DARK, kept),
                    () -> assertEquals("schemaVersion=2\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\n"
                            + "referenceWeekStart=\ntheme=DARK\n", Files.readString(configFile())),
                    () -> assertEquals(ConfigLoadResult.Status.NO_CYCLE, store().load().status()));
        }

        @Test
        @DisplayName("Generate and Reset add the Light theme to an older file and repair an invalid theme")
        void cycleSavesCompleteTheTheme() throws IOException {
            writeConfig("schemaVersion=1\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\n");
            assertEquals(ThemePreference.LIGHT, store().saveSchedule(new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2)).theme());
            assertTrue(Files.readString(configFile()).endsWith("theme=LIGHT\n"));

            writeConfig("schemaVersion=1\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\ntheme=PURPLE\n");
            assertEquals(ThemePreference.LIGHT, store().saveWithoutCycle().theme());
            assertEquals(NO_CYCLE_CONTENT, Files.readString(configFile()));
        }

        @Test
        @DisplayName("Generate replaces a file with an unknown schema, without trusting its theme")
        void scheduleSaveReplacesUnknownSchema() throws IOException {
            writeConfig("schemaVersion=3\ntheme=DARK\nsomething=else\n");
            assertEquals(ThemePreference.LIGHT, store().saveSchedule(new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1)).theme());
            assertEquals("schemaVersion=2\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\n"
                    + "referenceWeekStart=2026-12-13\ntheme=LIGHT\n", Files.readString(configFile()));
        }

        @ParameterizedTest(name = "a theme save refuses to replace \"{0}\"")
        @ValueSource(strings = {
                "schemaVersion=3\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\n",
                "remoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\n",
                "garbage without separators",
                "schemaVersion=1\nreferenceWeekStart=\\u00ZZ\n"})
        void themeSaveProtectsUnusableFile(String content) throws IOException {
            writeConfig(content);
            byte[] before = Files.readAllBytes(configFile());
            IOException failure = assertThrows(IOException.class, () -> store().saveTheme(ThemePreference.DARK));
            assertAll(
                    () -> assertTrue(describe(failure).endsWith("so it was not changed"),
                            () -> describe(failure)),
                    () -> assertArrayEquals(before, Files.readAllBytes(configFile())),
                    () -> assertEquals(List.of(Path.of("config.properties")), filesInConfigDirectory()));
        }

        @Test
        @DisplayName("A theme save names an unknown schema version")
        void themeSaveNamesUnknownSchema() throws IOException {
            writeConfig("schemaVersion=7\n");
            IOException failure = assertThrows(IOException.class, () -> store().saveTheme(ThemePreference.DARK));
            assertTrue(failure.getMessage().contains("unknown schemaVersion '7'"), failure::getMessage);
        }

        @Test
        @DisplayName("A theme save creates a missing file without a cycle")
        void themeSaveCreatesMissingFile() throws IOException {
            store().saveTheme(ThemePreference.DARK);
            assertEquals("schemaVersion=2\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\n"
                    + "theme=DARK\n", Files.readString(configFile()));
        }

        @Test
        @DisplayName("A failed theme save leaves the previous file intact")
        void failedThemeSaveKeepsFile() throws IOException {
            assumeTrue(Files.getFileStore(temporaryDirectory).supportsFileAttributeView("posix"),
                    "Requires POSIX permissions");
            writeConfig(DARK_CYCLE_CONTENT);
            Path directory = configFile().getParent();
            Files.setPosixFilePermissions(directory, PosixFilePermissions.fromString("r-x------"));
            try {
                assumeFalse(Files.isWritable(directory), "Permissions are not enforced (running as root?)");
                IOException failure = assertThrows(IOException.class, () -> store().saveTheme(ThemePreference.LIGHT));
                // The directory is named, not the internal temporary file.
                assertEquals("permission denied: " + directory, describe(failure));
            } finally {
                Files.setPosixFilePermissions(directory, PosixFilePermissions.fromString("rwx------"));
            }
            assertAll(
                    () -> assertEquals(DARK_CYCLE_CONTENT, Files.readString(configFile())),
                    () -> assertEquals(List.of(Path.of("config.properties")), filesInConfigDirectory()));
        }

        @Test
        @DisplayName("Concurrent theme and cycle saves never lose each other's entries")
        void concurrentSavesAreSerialized() throws Exception {
            ApplicationConfigStore shared = store();
            shared.load();
            WorkSchedule schedule = new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2);
            ExecutorService threads = Executors.newFixedThreadPool(4);
            try {
                List<Future<?>> saves = new ArrayList<>();
                CountDownLatch start = new CountDownLatch(1);
                for (int round = 0; round < 50; round++) {
                    ThemePreference theme = round % 2 == 0 ? ThemePreference.DARK : ThemePreference.LIGHT;
                    saves.add(threads.submit(() -> {
                        start.await();
                        shared.saveTheme(theme);
                        return null;
                    }));
                    saves.add(threads.submit(() -> {
                        start.await();
                        shared.saveSchedule(schedule);
                        return null;
                    }));
                }
                start.countDown();
                for (Future<?> save : saves) {
                    save.get(10, TimeUnit.SECONDS);
                }
            } finally {
                threads.shutdownNow();
            }
            // Whatever the order, every save read the file as the previous one left it: the cycle is
            // never lost by a theme save, nor the theme turned into something no one saved.
            ConfigLoadResult result = store().load();
            assertAll(
                    () -> assertEquals(schedule, result.schedule().orElseThrow()),
                    () -> assertTrue(result.theme().isPresent()),
                    () -> assertEquals(List.of(Path.of("config.properties")), filesInConfigDirectory()));
        }
    }

    @Nested
    @DisplayName("Schema version 2 and single-day schedules")
    class SchemaVersionTwo {

        private static final LocalDate WEEK_OF_NOVEMBER_29 = LocalDate.of(2026, 11, 29);
        private static final WorkSchedule WEDNESDAY =
                WorkSchedule.singleDayEveryFourWeeks(WEEK_OF_NOVEMBER_29, DayOfWeek.WEDNESDAY);
        private static final String WEDNESDAY_CONTENT = "schemaVersion=2\nscheduleType=SINGLE_DAY_EVERY_FOUR_WEEKS\n"
                + "referenceWeekStart=2026-11-29\nonSiteDay=WEDNESDAY\ntheme=LIGHT\n";
        private static final String LEGACY_WEEKLY_CONTENT =
                "schemaVersion=1\nremoteWeeks=2\nonSiteWeeks=2\nreferenceWeekStart=2026-12-13\ntheme=DARK\n";

        @Test
        @DisplayName("A single-day schedule is saved with only its own entries and restored by a new instance")
        void singleDayRoundTrip() throws IOException {
            store().load();
            store().saveSchedule(WEDNESDAY);

            ConfigLoadResult result = new ApplicationConfigStore(configFile()).load();

            WorkSchedule restored = result.schedule().orElseThrow();
            assertAll(
                    () -> assertEquals(WEDNESDAY_CONTENT + "language=ENGLISH\n", Files.readString(configFile())),
                    () -> assertEquals(ConfigLoadResult.Status.RESTORED, result.status()),
                    () -> assertEquals(WEDNESDAY, restored),
                    () -> assertEquals(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS, restored.getType()),
                    () -> assertEquals(WorkMode.ON_SITE, restored.getWorkMode(LocalDate.of(2026, 12, 30))),
                    () -> assertEquals(WorkMode.REMOTE, restored.getWorkMode(LocalDate.of(2026, 12, 31))),
                    () -> assertEquals(List.of(Path.of("config.properties")), filesInConfigDirectory()));
        }

        @ParameterizedTest(name = "{0} is saved and restored")
        @EnumSource(value = DayOfWeek.class, names = {"MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY"})
        void everyWorkingDayRoundTrips(DayOfWeek day) throws IOException {
            WorkSchedule schedule = WorkSchedule.singleDayEveryFourWeeks(WEEK_OF_NOVEMBER_29, day);
            store().saveSchedule(schedule);
            assertEquals(schedule, store().load().schedule().orElseThrow());
        }

        @Test
        @DisplayName("A weekly v2 file without a reference holds no schedule")
        void weeklyWithoutReference() throws IOException {
            writeConfig(NO_CYCLE_CONTENT);
            ConfigLoadResult result = store().load();
            assertAll(
                    () -> assertEquals(ConfigLoadResult.Status.NO_CYCLE, result.status()),
                    () -> assertEquals(NO_CYCLE_CONTENT, Files.readString(configFile())));
        }

        @Test
        @DisplayName("A legacy v1 weekly file loads with its theme and is not rewritten")
        void legacyWeeklyFileLoads() throws IOException {
            writeConfig(LEGACY_WEEKLY_CONTENT);
            ConfigLoadResult result = store().load();
            assertAll(
                    () -> assertEquals(new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2), result.schedule().orElseThrow()),
                    () -> assertEquals(Optional.of(ThemePreference.DARK), result.theme()),
                    () -> assertEquals(LEGACY_WEEKLY_CONTENT, Files.readString(configFile())));
        }

        @Test
        @DisplayName("A legacy v1 file without a reference or theme loads as no schedule and is not rewritten")
        void legacyNoCycleFileLoads() throws IOException {
            String content = "schemaVersion=1\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\n";
            writeConfig(content);
            ConfigLoadResult result = store().load();
            assertAll(
                    () -> assertEquals(ConfigLoadResult.Status.NO_CYCLE, result.status()),
                    () -> assertEquals(Optional.of(ThemePreference.LIGHT), result.theme()),
                    () -> assertEquals(content, Files.readString(configFile())));
        }

        @Test
        @DisplayName("A v1 file is always weekly: single-day entries in it are not read")
        void legacyFileIgnoresSingleDayEntries() throws IOException {
            writeConfig("schemaVersion=1\nscheduleType=SINGLE_DAY_EVERY_FOUR_WEEKS\nremoteWeeks=3\nonSiteWeeks=1\n"
                    + "referenceWeekStart=2026-12-13\nonSiteDay=MONDAY\n");
            assertEquals(new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1), store().load().schedule().orElseThrow());
        }

        @Test
        @DisplayName("Generate migrates a v1 file to v2, keeping its theme and unrelated entries")
        void generateMigratesLegacyFile() throws IOException {
            writeConfig("# old file\nschemaVersion=1\nremoteWeeks=2\nonSiteWeeks=2\nreferenceWeekStart=2026-12-13\n"
                    + "theme=DARK\nnote=kept\n");
            ThemePreference kept = store().saveSchedule(WEDNESDAY).theme();
            assertAll(
                    () -> assertEquals(ThemePreference.DARK, kept),
                    () -> assertEquals("schemaVersion=2\nscheduleType=SINGLE_DAY_EVERY_FOUR_WEEKS\n"
                            + "referenceWeekStart=2026-11-29\nonSiteDay=WEDNESDAY\ntheme=DARK\nnote=kept\n",
                            Files.readString(configFile())),
                    () -> assertEquals(WEDNESDAY, store().load().schedule().orElseThrow()));
        }

        @Test
        @DisplayName("Reset migrates a v1 file to the v2 state without a schedule")
        void resetMigratesLegacyFile() throws IOException {
            writeConfig(LEGACY_WEEKLY_CONTENT);
            store().saveWithoutCycle();
            assertEquals("schemaVersion=2\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\n"
                    + "theme=DARK\n", Files.readString(configFile()));
        }

        @Test
        @DisplayName("Switching weekly, single-day and weekly again leaves no stale entries of the other type")
        void switchingTypesRemovesStaleEntries() throws IOException {
            ApplicationConfigStore store = store();
            store.load();
            store.saveTheme(ThemePreference.DARK);
            store.saveSchedule(new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2));
            store.saveSchedule(WEDNESDAY);
            assertEquals("schemaVersion=2\nscheduleType=SINGLE_DAY_EVERY_FOUR_WEEKS\nreferenceWeekStart=2026-11-29\n"
                    + "onSiteDay=WEDNESDAY\ntheme=DARK\nlanguage=ENGLISH\n", Files.readString(configFile()));

            store.saveSchedule(new WorkSchedule(WEEK_OF_DECEMBER_13, 5, 1));
            assertEquals("schemaVersion=2\nscheduleType=WEEKLY\nremoteWeeks=5\nonSiteWeeks=1\n"
                    + "referenceWeekStart=2026-12-13\ntheme=DARK\nlanguage=ENGLISH\n", Files.readString(configFile()));
        }

        @Test
        @DisplayName("Reset after a single-day schedule removes the on-site day and keeps the theme")
        void resetAfterSingleDay() throws IOException {
            writeConfig(WEDNESDAY_CONTENT.replace("theme=LIGHT", "theme=DARK"));
            ThemePreference kept = store().saveWithoutCycle().theme();
            ConfigLoadResult result = new ApplicationConfigStore(configFile()).load();
            assertAll(
                    () -> assertEquals(ThemePreference.DARK, kept),
                    () -> assertEquals("schemaVersion=2\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\n"
                            + "referenceWeekStart=\ntheme=DARK\n", Files.readString(configFile())),
                    () -> assertEquals(ConfigLoadResult.Status.NO_CYCLE, result.status()));
        }

        @Test
        @DisplayName("A theme save keeps a v1 file in version 1 with its cycle")
        void themeSaveKeepsLegacySchema() throws IOException {
            writeConfig(LEGACY_WEEKLY_CONTENT);
            store().saveTheme(ThemePreference.LIGHT);
            assertAll(
                    () -> assertEquals(LEGACY_WEEKLY_CONTENT.replace("theme=DARK", "theme=LIGHT"),
                            Files.readString(configFile())),
                    () -> assertEquals(new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2),
                            store().load().schedule().orElseThrow()));
        }

        @Test
        @DisplayName("A theme save keeps the single-day schedule")
        void themeSaveKeepsSingleDay() throws IOException {
            store().saveSchedule(WEDNESDAY);
            store().saveTheme(ThemePreference.DARK);
            assertAll(
                    () -> assertEquals(WEDNESDAY_CONTENT.replace("theme=LIGHT", "theme=DARK"),
                            Files.readString(configFile())),
                    () -> assertEquals(WEDNESDAY, store().load().schedule().orElseThrow()));
        }

        @Test
        @DisplayName("A theme save keeps invalid v2 schedule entries exactly as they are")
        void themeSaveKeepsInvalidSingleDay() throws IOException {
            writeConfig("schemaVersion=2\nscheduleType=DAILY\nreferenceWeekStart=2026-11-30\nonSiteDay=SATURDAY\n");
            ConfigLoadResult before = store().load();
            store().saveTheme(ThemePreference.DARK);
            ConfigLoadResult after = store().load();
            assertAll(
                    () -> assertEquals("schemaVersion=2\nscheduleType=DAILY\nreferenceWeekStart=2026-11-30\n"
                            + "onSiteDay=SATURDAY\ntheme=DARK\n", Files.readString(configFile())),
                    () -> assertEquals(ConfigLoadResult.Status.INVALID, after.status()),
                    () -> assertEquals(before.warning(), after.warning()),
                    () -> assertEquals(Optional.of(ThemePreference.DARK), after.theme()));
        }

        @ParameterizedTest(name = "\"{0}\" is reported, left unchanged and keeps its valid theme")
        @ValueSource(strings = {
                "schemaVersion=2\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\ntheme=DARK\n",
                "schemaVersion=2\nscheduleType=\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\ntheme=DARK\n",
                "schemaVersion=2\nscheduleType=DAILY\nreferenceWeekStart=2026-11-29\nonSiteDay=WEDNESDAY\ntheme=DARK\n",
                "schemaVersion=2\nscheduleType=weekly\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\ntheme=DARK\n",
                "schemaVersion=2\nscheduleType=WEEKLY\nonSiteWeeks=1\nreferenceWeekStart=\ntheme=DARK\n",
                "schemaVersion=2\nscheduleType=WEEKLY\nremoteWeeks=53\nonSiteWeeks=1\nreferenceWeekStart=\ntheme=DARK\n",
                "schemaVersion=2\nscheduleType=WEEKLY\nreferenceWeekStart=2026-11-29\nonSiteDay=WEDNESDAY\ntheme=DARK\n",
                "schemaVersion=2\nscheduleType=SINGLE_DAY_EVERY_FOUR_WEEKS\nonSiteDay=WEDNESDAY\ntheme=DARK\n",
                "schemaVersion=2\nscheduleType=SINGLE_DAY_EVERY_FOUR_WEEKS\nreferenceWeekStart=\nonSiteDay=WEDNESDAY\ntheme=DARK\n",
                "schemaVersion=2\nscheduleType=SINGLE_DAY_EVERY_FOUR_WEEKS\nreferenceWeekStart=2026-11-29\ntheme=DARK\n",
                "schemaVersion=2\nscheduleType=SINGLE_DAY_EVERY_FOUR_WEEKS\nreferenceWeekStart=2026-11-29\nonSiteDay=\ntheme=DARK\n",
                "schemaVersion=2\nscheduleType=SINGLE_DAY_EVERY_FOUR_WEEKS\nreferenceWeekStart=2026-11-29\nonSiteDay=SATURDAY\ntheme=DARK\n",
                "schemaVersion=2\nscheduleType=SINGLE_DAY_EVERY_FOUR_WEEKS\nreferenceWeekStart=2026-11-29\nonSiteDay=SUNDAY\ntheme=DARK\n",
                "schemaVersion=2\nscheduleType=SINGLE_DAY_EVERY_FOUR_WEEKS\nreferenceWeekStart=2026-11-29\nonSiteDay=wednesday\ntheme=DARK\n",
                "schemaVersion=2\nscheduleType=SINGLE_DAY_EVERY_FOUR_WEEKS\nreferenceWeekStart=2026-11-29\nonSiteDay=3\ntheme=DARK\n",
                "schemaVersion=2\nscheduleType=SINGLE_DAY_EVERY_FOUR_WEEKS\nreferenceWeekStart=2026-12-02\nonSiteDay=WEDNESDAY\ntheme=DARK\n",
                "schemaVersion=2\nscheduleType=SINGLE_DAY_EVERY_FOUR_WEEKS\nreferenceWeekStart=2026-02-30\nonSiteDay=WEDNESDAY\ntheme=DARK\n",
                "schemaVersion=2\nscheduleType=SINGLE_DAY_EVERY_FOUR_WEEKS\nreferenceWeekStart=29/11/2026\nonSiteDay=WEDNESDAY\ntheme=DARK\n"
        })
        void reportsInvalidVersionTwoContent(String content) throws IOException {
            writeConfig(content);
            byte[] before = Files.readAllBytes(configFile());

            ConfigLoadResult result = store().load();

            assertAll(
                    () -> assertEquals(ConfigLoadResult.Status.INVALID, result.status()),
                    () -> assertTrue(result.schedule().isEmpty()),
                    () -> assertTrue(english(result.warning()).endsWith(
                            "Starting without a cycle; the file was not changed.")),
                    () -> assertEquals(Optional.of(ThemePreference.DARK), result.theme()),
                    () -> assertArrayEquals(before, Files.readAllBytes(configFile())));
        }

        @Test
        @DisplayName("Warnings name the problem of a v2 file in English")
        void versionTwoWarnings() throws IOException {
            writeConfig("schemaVersion=2\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\n");
            assertTrue(english(store().load().warning()).contains("'scheduleType' is missing"));

            writeConfig("schemaVersion=2\nscheduleType=DAILY\n");
            assertTrue(english(store().load().warning()).contains("unknown scheduleType 'DAILY'"));

            writeConfig("schemaVersion=2\nscheduleType=SINGLE_DAY_EVERY_FOUR_WEEKS\nreferenceWeekStart=2026-11-29\n"
                    + "onSiteDay=SATURDAY\n");
            assertTrue(english(store().load().warning()).contains(
                    "'onSiteDay' must be a working day from MONDAY to FRIDAY, but was 'SATURDAY'"));

            writeConfig("schemaVersion=2\nscheduleType=SINGLE_DAY_EVERY_FOUR_WEEKS\nreferenceWeekStart=\n"
                    + "onSiteDay=MONDAY\n");
            assertTrue(english(store().load().warning()).contains(
                    "'referenceWeekStart' must not be empty for a SINGLE_DAY_EVERY_FOUR_WEEKS schedule"));

            writeConfig("schemaVersion=2\nscheduleType=SINGLE_DAY_EVERY_FOUR_WEEKS\nreferenceWeekStart=2026-12-02\n"
                    + "onSiteDay=WEDNESDAY\n");
            assertTrue(english(store().load().warning()).contains(
                    "'referenceWeekStart' must be a Sunday, but was 2026-12-02 (WEDNESDAY)"));
        }

        @Test
        @DisplayName("Generate replaces an invalid v2 file")
        void generateReplacesInvalidVersionTwoFile() throws IOException {
            writeConfig("schemaVersion=2\nscheduleType=DAILY\nonSiteDay=SUNDAY\ntheme=DARK\n");
            store().saveSchedule(WEDNESDAY);
            assertEquals(WEDNESDAY_CONTENT.replace("theme=LIGHT", "theme=DARK"), Files.readString(configFile()));
        }

        @Test
        @DisplayName("A failed single-day save leaves the previous valid file intact")
        void failedSingleDaySaveKeepsPreviousFile() throws IOException {
            assumeTrue(Files.getFileStore(temporaryDirectory).supportsFileAttributeView("posix"),
                    "Requires POSIX permissions");
            WorkSchedule previous = new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1);
            store().saveSchedule(previous);
            byte[] before = Files.readAllBytes(configFile());

            Path directory = configFile().getParent();
            Files.setPosixFilePermissions(directory, PosixFilePermissions.fromString("r-x------"));
            try {
                assumeFalse(Files.isWritable(directory), "Permissions are not enforced (running as root?)");
                assertThrows(IOException.class, () -> store().saveSchedule(WEDNESDAY));
            } finally {
                Files.setPosixFilePermissions(directory, PosixFilePermissions.fromString("rwx------"));
            }
            assertAll(
                    () -> assertArrayEquals(before, Files.readAllBytes(configFile())),
                    () -> assertEquals(previous, store().load().schedule().orElseThrow()),
                    () -> assertEquals(List.of(Path.of("config.properties")), filesInConfigDirectory()));
        }

        @Test
        @DisplayName("Concurrent theme, weekly and single-day saves are serialized and leave a consistent file")
        void concurrentSavesAreSerialized() throws Exception {
            ApplicationConfigStore shared = store();
            shared.load();
            WorkSchedule weekly = new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2);
            ExecutorService threads = Executors.newFixedThreadPool(4);
            try {
                List<Future<?>> saves = new ArrayList<>();
                CountDownLatch start = new CountDownLatch(1);
                for (int round = 0; round < 50; round++) {
                    ThemePreference theme = round % 2 == 0 ? ThemePreference.DARK : ThemePreference.LIGHT;
                    WorkSchedule schedule = round % 2 == 0 ? weekly : WEDNESDAY;
                    saves.add(threads.submit(() -> {
                        start.await();
                        shared.saveTheme(theme);
                        return null;
                    }));
                    saves.add(threads.submit(() -> {
                        start.await();
                        shared.saveSchedule(schedule);
                        return null;
                    }));
                }
                start.countDown();
                for (Future<?> save : saves) {
                    save.get(10, TimeUnit.SECONDS);
                }
            } finally {
                threads.shutdownNow();
            }
            // Whichever save came last, the file holds exactly one complete schedule of one type.
            ConfigLoadResult result = store().load();
            Properties saved = new Properties();
            try (var input = Files.newInputStream(configFile())) {
                saved.load(input);
            }
            WorkSchedule restored = result.schedule().orElseThrow();
            assertAll(
                    () -> assertTrue(restored.equals(weekly) || restored.equals(WEDNESDAY), restored::toString),
                    () -> assertEquals(restored.getType() == ScheduleType.WEEKLY,
                            saved.containsKey("remoteWeeks"), "no stale weekly entries"),
                    () -> assertEquals(restored.getType() == ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS,
                            saved.containsKey("onSiteDay"), "no stale single-day entries"),
                    () -> assertTrue(result.theme().isPresent()),
                    () -> assertEquals(List.of(Path.of("config.properties")), filesInConfigDirectory()));
        }
    }

    @Test
    @DisplayName("Formatting escapes what Properties would otherwise read differently")
    void formatRoundTrips() throws IOException {
        Map<String, String> entries = new LinkedHashMap<>();
        entries.put("theme", "DARK");
        entries.put("odd key=:#!", " leading, trailing \t\n\r\f\\ #! = : \u00E9\u20AC ");
        entries.put("schemaVersion", "1");
        String formatted = ApplicationConfigStore.format(entries);
        Properties read = new Properties();
        read.load(new StringReader(formatted));
        assertAll(
                () -> assertTrue(formatted.startsWith("schemaVersion=1\ntheme=DARK\n"), formatted),
                () -> assertTrue(formatted.chars().allMatch(character -> character < 0x80), "plain ASCII"),
                () -> assertEquals(entries, Map.copyOf(read.entrySet().stream().collect(
                        java.util.stream.Collectors.toMap(entry -> (String) entry.getKey(), entry -> (String) entry.getValue())))));
    }
}
