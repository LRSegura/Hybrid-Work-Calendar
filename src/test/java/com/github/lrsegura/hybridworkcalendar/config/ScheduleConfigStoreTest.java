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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;

/**
 * File-based tests. Every test works in its own temporary directory, never in the real home.
 */
class ScheduleConfigStoreTest {

    private static final String NO_CYCLE_CONTENT =
            "schemaVersion=1\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\n";
    private static final LocalDate WEEK_OF_DECEMBER_13 = LocalDate.of(2026, 12, 13);

    @TempDir
    Path temporaryDirectory;

    private Path configFile() {
        return temporaryDirectory.resolve(".hybrid-work-calendar").resolve("config.properties");
    }

    private ScheduleConfigStore store() {
        return new ScheduleConfigStore(configFile());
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
        assertEquals(expected, ScheduleConfigStore.defaultConfigFile());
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
                    () -> assertEquals(NO_CYCLE_CONTENT, Files.readString(configFile())),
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
            ScheduleConfigStore store = new ScheduleConfigStore(blocker.resolve("config.properties"));

            ConfigLoadResult result = store.load();

            assertAll(
                    () -> assertEquals(ConfigLoadResult.Status.UNAVAILABLE, result.status()),
                    () -> assertTrue(result.warning().orElseThrow().startsWith("Could not create the configuration file")),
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
            store().save(schedule);

            ConfigLoadResult result = new ScheduleConfigStore(configFile()).load();

            WorkSchedule restored = result.schedule().orElseThrow();
            assertAll(
                    () -> assertEquals(ConfigLoadResult.Status.RESTORED, result.status()),
                    () -> assertEquals(schedule, restored),
                    () -> assertEquals(WorkMode.ON_SITE, restored.getWorkMode(LocalDate.of(2026, 12, 14))),
                    () -> assertEquals(WorkMode.REMOTE, restored.getWorkMode(LocalDate.of(2026, 12, 21))),
                    () -> assertEquals("schemaVersion=1\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=2026-12-13\n",
                            Files.readString(configFile())));
        }

        @Test
        @DisplayName("T27 a saved 2x2 cycle is restored with the same classification")
        void restoresTwoByTwo() throws IOException {
            WorkSchedule schedule = new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2);
            store().save(schedule);

            WorkSchedule restored = new ScheduleConfigStore(configFile()).load().schedule().orElseThrow();

            assertEquals(schedule, restored);
            for (int day = -400; day <= 400; day++) {
                LocalDate date = WEEK_OF_DECEMBER_13.plusDays(day);
                assertEquals(schedule.getWorkMode(date), restored.getWorkMode(date), date::toString);
            }
        }

        @Test
        @DisplayName("Saving again replaces the previous cycle and leaves no temporary files")
        void savingReplacesFileWithoutLeftovers() throws IOException {
            ScheduleConfigStore store = store();
            store.save(new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1));
            store.save(new WorkSchedule(LocalDate.of(2027, 1, 3), 52, 52));

            assertAll(
                    () -> assertEquals(new WorkSchedule(LocalDate.of(2027, 1, 3), 52, 52),
                            store.load().schedule().orElseThrow()),
                    () -> assertEquals(List.of(Path.of("config.properties")), filesInConfigDirectory()));
        }

        @Test
        @DisplayName("T29 a reset file holds 3x1 without a reference and restores no cycle")
        void resetRemovesCycle() throws IOException {
            store().save(new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2));
            store().saveWithoutCycle();

            ConfigLoadResult result = new ScheduleConfigStore(configFile()).load();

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
                    () -> assertTrue(result.warning().orElseThrow().contains("cannot be used")),
                    () -> assertTrue(result.warning().orElseThrow().endsWith(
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
            writeConfig("schemaVersion=2\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\n");
            assertTrue(store().load().warning().orElseThrow().contains("unknown schemaVersion '2'"));

            writeConfig("schemaVersion=1\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=2026-12-14\n");
            assertTrue(store().load().warning().orElseThrow()
                    .contains("'referenceWeekStart' must be a Sunday, but was 2026-12-14 (MONDAY)"));

            writeConfig("schemaVersion=1\nremoteWeeks=60\nonSiteWeeks=1\nreferenceWeekStart=\n");
            assertTrue(store().load().warning().orElseThrow()
                    .contains("'remoteWeeks' must be a whole number between 1 and 52, but was '60'"));
        }

        @Test
        @DisplayName("T28 an explicit save replaces an invalid file")
        void explicitSaveReplacesInvalidFile() throws IOException {
            writeConfig("schemaVersion=99\n");
            store().save(new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1));
            assertEquals(ConfigLoadResult.Status.RESTORED, store().load().status());
        }

        @Test
        @DisplayName("A configuration path that is a directory is reported as unavailable")
        void directoryInsteadOfFile() throws IOException {
            Files.createDirectories(configFile());
            ConfigLoadResult result = store().load();
            assertAll(
                    () -> assertEquals(ConfigLoadResult.Status.UNAVAILABLE, result.status()),
                    () -> assertTrue(result.warning().orElseThrow().startsWith("Could not read the configuration file")),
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
                    () -> store().save(new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1)));
            assertThrows(IOException.class, () -> store().saveWithoutCycle());
            // The error names the configuration file, not the internal temporary file.
            String description = ScheduleConfigStore.describe(failure);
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
            store().save(previous);
            byte[] before = Files.readAllBytes(configFile());

            Path directory = configFile().getParent();
            Files.setPosixFilePermissions(directory, PosixFilePermissions.fromString("r-x------"));
            try {
                assumeFalse(Files.isWritable(directory), "Permissions are not enforced (running as root?)");
                IOException failure = assertThrows(IOException.class,
                        () -> store().save(new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2)));
                assertTrue(ScheduleConfigStore.describe(failure).startsWith("permission denied"),
                        () -> ScheduleConfigStore.describe(failure));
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
                        () -> assertTrue(result.warning().orElseThrow().contains("permission denied")));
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
        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> new ConfigLoadResult(
                        ConfigLoadResult.Status.NO_CYCLE, java.util.Optional.of(schedule), java.util.Optional.empty())),
                () -> assertThrows(IllegalArgumentException.class, () -> new ConfigLoadResult(
                        ConfigLoadResult.Status.INVALID, java.util.Optional.empty(), java.util.Optional.empty())),
                () -> assertEquals(schedule, ConfigLoadResult.restored(schedule).schedule().orElseThrow()));
    }
}
