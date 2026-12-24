package com.github.lrsegura.hybridworkcalendar;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.MissingResourceException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.github.lrsegura.hybridworkcalendar.config.ApplicationConfigStore;
import com.github.lrsegura.hybridworkcalendar.config.ConfigLoadResult;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * The language the application starts in (RF-16), resolved before any window exists, and the
 * configuration warnings logged with it. Every test reads its configuration from its own temporary
 * directory, never from the real home.
 */
class MainStartupLanguageTest {

    private static final String WEEKLY_V2 =
            "schemaVersion=2\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=2026-12-13\n";

    @TempDir
    Path temporaryDirectory;

    @Test
    @DisplayName("The saved language is used when its texts can be loaded")
    void savedLanguage() {
        assertSame(Messages.of(ApplicationLanguage.SPANISH),
                Main.startupMessages(ApplicationLanguage.SPANISH, Messages::of));
        assertSame(Messages.english(), Main.startupMessages(ApplicationLanguage.ENGLISH, Messages::of));
    }

    @Test
    @DisplayName("Spanish texts that cannot be used start the application in English")
    void brokenSpanishFallsBackToEnglish() {
        List<ApplicationLanguage> asked = new ArrayList<>();
        Messages messages = Main.startupMessages(ApplicationLanguage.SPANISH, language -> {
            asked.add(language);
            if (language == ApplicationLanguage.SPANISH) {
                throw new MissingResourceException("damaged", Messages.class.getName(), "");
            }
            return Messages.of(language);
        });
        assertEquals(ApplicationLanguage.ENGLISH, messages.getLanguage());
        assertEquals(List.of(ApplicationLanguage.SPANISH, ApplicationLanguage.ENGLISH), asked);
    }

    @Test
    @DisplayName("Without usable English texts the application cannot start")
    void brokenEnglishIsFatal() {
        assertThrows(MissingResourceException.class, () -> Main.startupMessages(ApplicationLanguage.SPANISH, language -> {
            throw new MissingResourceException("damaged", Messages.class.getName(), "");
        }));
    }

    // ---- With the configuration warnings, as main(...) runs it -----------------------------

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"theme=PURPLE\n", "language=FRENCH\n", "theme=PURPLE\nlanguage=\n", "theme=DARK\n",
            "theme=DARK\nlanguage=SPANISH\n"})
    @DisplayName("Without usable English texts startup fails with their error, whatever warnings the file has")
    void brokenEnglishIsFatalWithWarnings(String preferences) throws IOException {
        String content = WEEKLY_V2 + preferences;
        ConfigLoadResult loaded = load(content);
        MissingResourceException damaged = new MissingResourceException("damaged", Messages.class.getName(), "");
        List<String> logged = new ArrayList<>();
        // Every language is checked against the English texts, so none can be loaded without them.
        MissingResourceException thrown = assertThrows(MissingResourceException.class,
                () -> Main.startupMessages(loaded, language -> {
                    throw damaged;
                }, logged::add));
        assertAll(
                () -> assertSame(damaged, thrown, "the error of the texts reaches the startup error handler"),
                () -> assertEquals(List.of(), logged, "no warning is rendered without the English texts"),
                () -> assertEquals(content, readConfig(), "the file is not rewritten"));
    }

    @Test
    @DisplayName("Spanish texts that cannot be used start in English, log the warnings and keep the saved Spanish")
    void brokenSpanishWithWarnings() throws IOException {
        String content = WEEKLY_V2 + "theme=PURPLE\nlanguage=SPANISH\n";
        ConfigLoadResult loaded = load(content);
        List<String> logged = new ArrayList<>();
        Messages messages = Main.startupMessages(loaded, language -> {
            if (language == ApplicationLanguage.SPANISH) {
                throw new MissingResourceException("damaged", Messages.class.getName(), "");
            }
            return Messages.of(language);
        }, logged::add);
        assertAll(
                () -> assertEquals(ApplicationLanguage.ENGLISH, messages.getLanguage()),
                () -> assertEquals(List.of(Messages.english().render(loaded.themeWarning().orElseThrow())), logged),
                () -> assertEquals(content, readConfig(), "the saved Spanish is kept"));
    }

    @Test
    @DisplayName("With usable texts the saved language starts and the theme warning is logged in English")
    void usableTextsWithThemeWarning() throws IOException {
        ConfigLoadResult loaded = load(WEEKLY_V2 + "theme=PURPLE\nlanguage=SPANISH\n");
        List<String> logged = new ArrayList<>();
        Messages messages = Main.startupMessages(loaded, Messages::of, logged::add);
        assertAll(
                () -> assertSame(Messages.of(ApplicationLanguage.SPANISH), messages),
                () -> assertEquals(1, logged.size()),
                () -> assertTrue(logged.getFirst().contains("PURPLE"), logged::toString),
                () -> assertEquals(Messages.english().render(loaded.themeWarning().orElseThrow()), logged.getFirst()));
    }

    @Test
    @DisplayName("An invalid language starts in English with both warnings logged in English")
    void usableTextsWithBothWarnings() throws IOException {
        ConfigLoadResult loaded = load(WEEKLY_V2 + "theme=PURPLE\nlanguage=FRENCH\n");
        List<String> logged = new ArrayList<>();
        Messages messages = Main.startupMessages(loaded, Messages::of, logged::add);
        assertAll(
                () -> assertSame(Messages.english(), messages),
                () -> assertEquals(List.of(Messages.english().render(loaded.themeWarning().orElseThrow()),
                        Messages.english().render(loaded.languageWarning().orElseThrow())), logged));
    }

    @Test
    @DisplayName("A valid file logs nothing")
    void validFileLogsNothing() throws IOException {
        List<String> logged = new ArrayList<>();
        Messages messages = Main.startupMessages(load(WEEKLY_V2 + "theme=DARK\nlanguage=SPANISH\n"), Messages::of,
                logged::add);
        assertAll(
                () -> assertSame(Messages.of(ApplicationLanguage.SPANISH), messages),
                () -> assertEquals(List.of(), logged));
    }

    private Path configFile() {
        return temporaryDirectory.resolve(".hybrid-work-calendar").resolve("config.properties");
    }

    private ConfigLoadResult load(String content) throws IOException {
        Files.createDirectories(configFile().getParent());
        Files.writeString(configFile(), content, StandardCharsets.ISO_8859_1);
        return new ApplicationConfigStore(configFile()).load();
    }

    private String readConfig() throws IOException {
        return Files.readString(configFile(), StandardCharsets.ISO_8859_1);
    }
}
