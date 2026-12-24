package com.github.lrsegura.hybridworkcalendar.config;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * The saved language (RF-16): read, validated and kept like the theme. Every test works in its
 * own temporary directory, never in the real home.
 */
class ApplicationConfigStoreLanguageTest {

    private static final String WEEKLY_V1 = "schemaVersion=1\nremoteWeeks=2\nonSiteWeeks=2\nreferenceWeekStart=2026-12-13\n";
    private static final String WEEKLY_V2 =
            "schemaVersion=2\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=2026-12-13\n";
    private static final WorkSchedule WEDNESDAY =
            WorkSchedule.singleDayEveryFourWeeks(LocalDate.of(2026, 11, 29), DayOfWeek.WEDNESDAY);

    @TempDir
    Path temporaryDirectory;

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

    private String readConfig() throws IOException {
        return Files.readString(configFile(), StandardCharsets.ISO_8859_1);
    }

    @Nested
    @DisplayName("Reading")
    class Reading {

        @Test
        @DisplayName("The first start writes English")
        void firstStartWritesEnglish() throws IOException {
            ConfigLoadResult result = store().load();
            assertAll(
                    () -> assertEquals(ConfigLoadResult.Status.CREATED, result.status()),
                    () -> assertEquals(ApplicationLanguage.ENGLISH, result.startupLanguage()),
                    () -> assertTrue(readConfig().endsWith("theme=LIGHT\nlanguage=ENGLISH\n"), this::toString));
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {WEEKLY_V1, WEEKLY_V2 + "theme=DARK\n"})
        @DisplayName("Without a language, either schema version opens in English, without a warning or a rewrite")
        void absentMeansEnglish(String content) throws IOException {
            writeConfig(content);
            ConfigLoadResult result = store().load();
            assertAll(
                    () -> assertEquals(ConfigLoadResult.Status.RESTORED, result.status()),
                    () -> assertEquals(Optional.of(ApplicationLanguage.ENGLISH), result.language()),
                    () -> assertTrue(result.languageWarning().isEmpty()),
                    () -> assertEquals(content, readConfig(), "the file is not rewritten to add the language"));
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(ApplicationLanguage.class)
        @DisplayName("Each saved language is read back, in both schema versions")
        void readsEachLanguage(ApplicationLanguage language) throws IOException {
            for (String cycle : new String[] {WEEKLY_V1, WEEKLY_V2}) {
                writeConfig(cycle + "language=" + language.name() + "\n");
                ConfigLoadResult result = store().load();
                assertAll(
                        () -> assertEquals(ConfigLoadResult.Status.RESTORED, result.status()),
                        () -> assertEquals(language, result.startupLanguage()),
                        () -> assertTrue(result.languageWarning().isEmpty()));
            }
        }

        @ParameterizedTest(name = "\"{0}\"")
        @ValueSource(strings = {"", "spanish", "Spanish", "ES", "es", "FRENCH", "SPANISH_ES"})
        @DisplayName("An empty or unknown language opens in English with a warning, and the cycle and theme stay valid")
        void unknownLanguage(String value) throws IOException {
            String content = WEEKLY_V2 + "theme=DARK\nlanguage=" + value + "\n";
            writeConfig(content);
            ConfigLoadResult result = store().load();
            String warning = Messages.english().render(result.languageWarning().orElseThrow());
            assertAll(
                    () -> assertEquals(ConfigLoadResult.Status.RESTORED, result.status()),
                    () -> assertEquals(ThemePreference.DARK, result.startupTheme()),
                    () -> assertTrue(result.language().isEmpty()),
                    () -> assertEquals(ApplicationLanguage.ENGLISH, result.startupLanguage()),
                    () -> assertTrue(warning.contains("unknown language '" + value + "'"), warning),
                    () -> assertTrue(warning.endsWith("The file was not changed."), warning),
                    () -> assertEquals(content, readConfig()));
        }

        @Test
        @DisplayName("A valid language is used with an invalid cycle or an invalid theme")
        void validLanguageWithInvalidCycleOrTheme() throws IOException {
            writeConfig("schemaVersion=2\nscheduleType=WEEKLY\nremoteWeeks=x\nonSiteWeeks=1\nreferenceWeekStart=\n"
                    + "language=SPANISH\n");
            ConfigLoadResult invalidCycle = store().load();
            writeConfig(WEEKLY_V2 + "theme=PURPLE\nlanguage=SPANISH\n");
            ConfigLoadResult invalidTheme = store().load();
            assertAll(
                    () -> assertEquals(ConfigLoadResult.Status.INVALID, invalidCycle.status()),
                    () -> assertEquals(ApplicationLanguage.SPANISH, invalidCycle.startupLanguage()),
                    () -> assertEquals(ConfigLoadResult.Status.RESTORED, invalidTheme.status()),
                    () -> assertTrue(invalidTheme.themeWarning().isPresent()),
                    () -> assertEquals(ApplicationLanguage.SPANISH, invalidTheme.startupLanguage()));
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"schemaVersion=3\nlanguage=SPANISH\n", "remoteWeeks=3\nlanguage=SPANISH\n",
                "language=SPANISH\nreferenceWeekStart=\\u00ZZ\n"})
        @DisplayName("An unknown schema or a malformed file opens in English and is kept as it is")
        void unreliableFileOpensInEnglish(String content) throws IOException {
            writeConfig(content);
            ConfigLoadResult result = store().load();
            assertAll(
                    () -> assertTrue(result.language().isEmpty()),
                    () -> assertEquals(ApplicationLanguage.ENGLISH, result.startupLanguage()),
                    () -> assertEquals(content, readConfig()));
        }

        @Test
        @DisplayName("The load warnings are shown in the language asked for")
        void warningsInEachLanguage() throws IOException {
            writeConfig("schemaVersion=3\n");
            ConfigLoadResult result = store().load();
            String english = Messages.english().render(result.warning().orElseThrow());
            String spanish = Messages.of(ApplicationLanguage.SPANISH).render(result.warning().orElseThrow());
            assertAll(
                    () -> assertTrue(english.contains("unknown schemaVersion '3'"), english),
                    () -> assertTrue(spanish.contains("'3'") && spanish.contains(configFile().toString())
                            && !spanish.equals(english), spanish));
        }
    }

    @Nested
    @DisplayName("Saving")
    class Saving {

        @Test
        @DisplayName("A language save keeps the schema version and every other entry")
        void languageSaveKeepsEverything() throws IOException {
            writeConfig(WEEKLY_V1 + "theme=DARK\nnote=kept\n");
            store().saveLanguage(ApplicationLanguage.SPANISH);
            assertEquals(WEEKLY_V1 + "theme=DARK\nlanguage=SPANISH\nnote=kept\n", readConfig());
            store().saveLanguage(ApplicationLanguage.ENGLISH);
            assertEquals(WEEKLY_V1 + "theme=DARK\nlanguage=ENGLISH\nnote=kept\n", readConfig());
        }

        @Test
        @DisplayName("A language save keeps an invalid cycle as it is")
        void languageSaveKeepsInvalidCycle() throws IOException {
            String invalid = "schemaVersion=2\nscheduleType=WEEKLY\nremoteWeeks=x\nonSiteWeeks=1\nreferenceWeekStart=\n";
            writeConfig(invalid);
            store().saveLanguage(ApplicationLanguage.SPANISH);
            assertEquals(invalid + "language=SPANISH\n", readConfig());
        }

        @Test
        @DisplayName("A language save without a file creates it without a cycle")
        void languageSaveWithoutFile() throws IOException {
            store().saveLanguage(ApplicationLanguage.SPANISH);
            ConfigLoadResult result = store().load();
            assertAll(
                    () -> assertEquals(ConfigLoadResult.Status.NO_CYCLE, result.status()),
                    () -> assertEquals(ApplicationLanguage.SPANISH, result.startupLanguage()),
                    () -> assertEquals(ThemePreference.LIGHT, result.startupTheme()));
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"schemaVersion=3\ntheme=DARK\n", "remoteWeeks=3\n", "theme=DARK\nreferenceWeekStart=\\u00ZZ\n"})
        @DisplayName("A language save never rewrites an unknown schema or a malformed file")
        void languageSaveRefusesUnreliableFile(String content) throws IOException {
            writeConfig(content);
            assertThrows(IOException.class, () -> store().saveLanguage(ApplicationLanguage.SPANISH));
            assertEquals(content, readConfig());
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(ApplicationLanguage.class)
        @DisplayName("Generate and Reset keep a valid language and report it as saved")
        void cycleSavesKeepLanguage(ApplicationLanguage language) throws IOException {
            writeConfig(WEEKLY_V2 + "theme=DARK\nlanguage=" + language.name() + "\n");
            SavedPreferences generated = store().saveSchedule(WEDNESDAY);
            String afterGenerate = readConfig();
            SavedPreferences reset = store().saveWithoutCycle();
            SavedPreferences expected = new SavedPreferences(ThemePreference.DARK, Optional.of(language));
            assertAll(
                    () -> assertEquals(expected, generated),
                    () -> assertTrue(afterGenerate.endsWith("theme=DARK\nlanguage=" + language.name() + "\n"),
                            afterGenerate),
                    () -> assertEquals(expected, reset),
                    () -> assertEquals("schemaVersion=2\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\n"
                            + "referenceWeekStart=\ntheme=DARK\nlanguage=" + language.name() + "\n", readConfig()));
        }

        @ParameterizedTest(name = "language={0}")
        @ValueSource(strings = {"FRENCH", "KLINGON", "", "english"})
        @DisplayName("Generate and Reset keep an empty or unknown language as written and report no saved language")
        void cycleSavesKeepInvalidLanguage(String value) throws IOException {
            writeConfig(WEEKLY_V2 + "theme=DARK\nlanguage=" + value + "\n");
            SavedPreferences generated = store().saveSchedule(WEDNESDAY);
            String afterGenerate = readConfig();
            SavedPreferences reset = store().saveWithoutCycle();
            SavedPreferences expected = new SavedPreferences(ThemePreference.DARK, Optional.empty());
            assertAll(
                    () -> assertEquals(expected, generated, "English takes effect, but the file does not hold it"),
                    () -> assertTrue(afterGenerate.endsWith("\nlanguage=" + value + "\n"), "not silently normalized"),
                    () -> assertEquals(expected, reset),
                    () -> assertTrue(readConfig().endsWith("\nlanguage=" + value + "\n"), "not silently normalized"));
        }

        @Test
        @DisplayName("Generate and Reset on a file without a language do not add one and report English as saved")
        void cycleSaveWithoutLanguage() throws IOException {
            writeConfig(WEEKLY_V1 + "theme=DARK\n");
            SavedPreferences generated = store().saveSchedule(WEDNESDAY);
            SavedPreferences reset = store().saveWithoutCycle();
            SavedPreferences expected = new SavedPreferences(ThemePreference.DARK, Optional.of(ApplicationLanguage.ENGLISH));
            assertAll(
                    () -> assertEquals(expected, generated),
                    () -> assertEquals(expected, reset),
                    () -> assertTrue(!readConfig().contains("language"), this::toString));
        }

        @ParameterizedTest(name = "language={0}")
        @ValueSource(strings = {"FRENCH", ""})
        @DisplayName("A language save repairs an invalid language and keeps everything else")
        void languageSaveRepairsInvalidLanguage(String value) throws IOException {
            writeConfig(WEEKLY_V2 + "theme=DARK\nnote=kept\nlanguage=" + value + "\n");
            store().saveLanguage(ApplicationLanguage.ENGLISH);
            ConfigLoadResult result = store().load();
            assertAll(
                    () -> assertEquals(WEEKLY_V2 + "theme=DARK\nlanguage=ENGLISH\nnote=kept\n", readConfig()),
                    () -> assertEquals(Optional.of(ApplicationLanguage.ENGLISH), result.language()),
                    () -> assertTrue(result.languageWarning().isEmpty()));
        }

        @Test
        @DisplayName("Theme and language saves keep each other")
        void themeAndLanguageKeepEachOther() throws IOException {
            store().load();
            store().saveLanguage(ApplicationLanguage.SPANISH);
            store().saveTheme(ThemePreference.DARK);
            store().saveLanguage(ApplicationLanguage.ENGLISH);
            store().saveTheme(ThemePreference.LIGHT);
            store().saveLanguage(ApplicationLanguage.SPANISH);
            ConfigLoadResult result = store().load();
            assertAll(
                    () -> assertEquals(ThemePreference.LIGHT, result.startupTheme()),
                    () -> assertEquals(ApplicationLanguage.SPANISH, result.startupLanguage()),
                    () -> assertEquals(ConfigLoadResult.Status.NO_CYCLE, result.status()));
        }

        @Test
        @DisplayName("A version 2 file with a language stays readable as before: the language is one more entry")
        void olderReadersIgnoreTheEntry() throws IOException {
            writeConfig(WEEKLY_V2 + "theme=DARK\n");
            store().saveLanguage(ApplicationLanguage.SPANISH);
            java.util.Properties properties = new java.util.Properties();
            try (var reader = Files.newBufferedReader(configFile(), StandardCharsets.ISO_8859_1)) {
                properties.load(reader);
            }
            assertAll(
                    () -> assertEquals("2", properties.getProperty("schemaVersion")),
                    () -> assertEquals("2026-12-13", properties.getProperty("referenceWeekStart")),
                    () -> assertEquals("DARK", properties.getProperty("theme")),
                    () -> assertEquals("SPANISH", properties.getProperty("language")));
        }
    }
}
