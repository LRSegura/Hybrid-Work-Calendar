package com.github.lrsegura.hybridworkcalendar.i18n;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.Year;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.MissingResourceException;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** I18N-01, I18N-02: the bundles themselves, and the formatting of texts and dates. */
class MessagesTest {

    private static final Messages ENGLISH = Messages.english();
    private static final Messages SPANISH = Messages.of(ApplicationLanguage.SPANISH);

    private Locale hostLocale;

    @BeforeEach
    void useAnUnrelatedHostLocale() {
        // The texts must not depend on the system's language.
        hostLocale = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("tr-TR"));
    }

    @AfterEach
    void restoreHostLocale() {
        Locale.setDefault(hostLocale);
    }

    /** The lines of a bundle file, as written: key and raw value, in order. */
    private static List<Map.Entry<String, String>> rawEntries(ApplicationLanguage language) throws IOException {
        try (InputStream input = Messages.class.getResourceAsStream(
                Messages.RESOURCE_FOLDER + Messages.bundleFileName(language))) {
            String text = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            List<Map.Entry<String, String>> entries = new ArrayList<>();
            for (String line : text.split("\n", -1)) {
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                int separator = line.indexOf('=');
                assertTrue(separator > 0, "Not a key=value line: " + line);
                assertFalse(line.endsWith("\\"), "Continuation lines are not used: " + line);
                entries.add(Map.entry(line.substring(0, separator), line.substring(separator + 1)));
            }
            return entries;
        }
    }

    private static Properties properties(ApplicationLanguage language) throws IOException {
        Properties properties = new Properties();
        try (InputStream input = Messages.class.getResourceAsStream(
                Messages.RESOURCE_FOLDER + Messages.bundleFileName(language))) {
            properties.load(new java.io.InputStreamReader(input, StandardCharsets.UTF_8));
        }
        return properties;
    }

    @Nested
    class Bundles {

        @ParameterizedTest
        @EnumSource(ApplicationLanguage.class)
        void haveNoDuplicateOrBlankKeys(ApplicationLanguage language) throws IOException {
            Set<String> seen = new TreeSet<>();
            for (Map.Entry<String, String> entry : rawEntries(language)) {
                assertTrue(seen.add(entry.getKey()), "Duplicate key " + entry.getKey() + " in " + language);
                assertFalse(entry.getValue().isBlank(), "Blank text for " + entry.getKey() + " in " + language);
            }
        }

        @Test
        void spanishHasExactlyTheEnglishKeys() throws IOException {
            assertEquals(properties(ApplicationLanguage.ENGLISH).stringPropertyNames(),
                    properties(ApplicationLanguage.SPANISH).stringPropertyNames());
        }

        @ParameterizedTest
        @EnumSource(ApplicationLanguage.class)
        void everyTextIsAValidPatternWithTheEnglishArguments(ApplicationLanguage language) throws IOException {
            Properties english = properties(ApplicationLanguage.ENGLISH);
            Properties own = properties(language);
            for (String key : own.stringPropertyNames()) {
                String pattern = own.getProperty(key);
                new MessageFormat(pattern, language.getLocale());
                assertTrue(Messages.usesValidArguments(key, pattern, english.getProperty(key)),
                        "Arguments of " + key + " in " + language);
                // A lone apostrophe would quote the rest of the text and hide its arguments.
                assertFalse(pattern.replace("''", "").contains("'"), "Lone apostrophe in " + key + " in " + language);
            }
        }

        @ParameterizedTest
        @EnumSource(ApplicationLanguage.class)
        void mnemonicsAreLettersOfTheirLabels(ApplicationLanguage language) {
            Messages messages = Messages.of(language);
            Map<String, String> labels = new LinkedHashMap<>();
            for (String key : messages.keys()) {
                if (key.endsWith(".mnemonic")) {
                    labels.put(key, key.substring(0, key.length() - ".mnemonic".length()));
                }
            }
            assertFalse(labels.isEmpty());
            for (Map.Entry<String, String> entry : labels.entrySet()) {
                char letter = messages.mnemonic(entry.getKey());
                String label = messages.format(entry.getValue(), "2027");
                assertTrue(label.toLowerCase(language.getLocale()).indexOf(Character.toLowerCase(letter)) >= 0,
                        letter + " is not in " + label);
            }
        }

        @Test
        void noLanguageFallsBackToTheSystemLanguage() {
            Locale.setDefault(Locale.forLanguageTag("es-ES"));
            assertEquals("Generate", ENGLISH.text("settings.generate"));
            Locale.setDefault(Locale.ENGLISH);
            assertEquals("Generar", SPANISH.text("settings.generate"));
        }

        @Test
        void argumentRules() {
            assertTrue(Messages.usesValidArguments("export.pdf.success", "{1}: {0}", "{0} to {1}"));
            assertFalse(Messages.usesValidArguments("export.pdf.success", "{0}", "{0} to {1}"));
            assertFalse(Messages.usesValidArguments("export.pdf.success", "{0} {1} {2}", "{0} to {1}"));
            assertTrue(Messages.usesValidArguments("format.date.medium", "{0} {2} {4}", "{0}, {3} {1}, {4}"));
            assertFalse(Messages.usesValidArguments("format.date.medium", "{0} {5}", "{0}, {3} {1}, {4}"));
            for (String key : Messages.FORMAT_ARGUMENTS.keySet()) {
                assertTrue(ENGLISH.keys().contains(key), key);
            }
        }

        @Test
        void loadedOnce() {
            assertSame(SPANISH, Messages.of(ApplicationLanguage.SPANISH));
        }

        @Test
        void unknownKeyIsAnError() {
            assertThrows(MissingResourceException.class, () -> ENGLISH.text("no.such.key"));
        }
    }

    @Nested
    class Languages {

        @Test
        void autonymsAndConfigurationValues() {
            assertEquals("English", ApplicationLanguage.ENGLISH.getAutonym());
            assertEquals("Español", ApplicationLanguage.SPANISH.getAutonym());
            assertEquals(ApplicationLanguage.ENGLISH, ApplicationLanguage.DEFAULT);
            assertEquals(Optional.of(ApplicationLanguage.SPANISH), ApplicationLanguage.parse("SPANISH"));
            for (String invalid : new String[] {"spanish", "es", " SPANISH", "", "FRENCH"}) {
                assertEquals(Optional.empty(), ApplicationLanguage.parse(invalid), invalid);
            }
            assertEquals(Optional.empty(), ApplicationLanguage.parse(null));
        }

        @Test
        void locales() {
            assertEquals(Locale.ENGLISH, ApplicationLanguage.ENGLISH.getLocale());
            assertEquals("es", ApplicationLanguage.SPANISH.getLocale().toLanguageTag());
        }
    }

    @Nested
    class Formatting {

        @Test
        void apostrophesAndArguments() {
            assertEquals("this folder's file system cannot create the file safely",
                    ENGLISH.text("export.file.cannotPublishNew"));
            assertEquals("'remoteWeeks' is missing", ENGLISH.format("config.reason.missing", "remoteWeeks"));
            assertEquals("falta 'remoteWeeks'", SPANISH.format("config.reason.missing", "remoteWeeks"));
        }

        @Test
        void numbersHaveNoGrouping() {
            assertEquals("Exported 1234 workdays for 2027 to x.ics.",
                    ENGLISH.format("export.ics.success.many", 1234, LocalizedValue.year(Year.of(2027)), "x.ics"));
            assertEquals("Se exportaron 1234 días laborables de 2027 a x.ics.",
                    SPANISH.format("export.ics.success.many", 1234, LocalizedValue.year(Year.of(2027)), "x.ics"));
        }

        @Test
        void messagesRenderInTheLanguageTheyAreShownIn() {
            LocalizedMessage message = LocalizedMessage.of("export.ics.noMatches",
                    LocalizedValue.monthInSentence(YearMonth.of(2027, 1)));
            assertEquals("No matching workdays in January 2027. Choose another period or workday filter.",
                    ENGLISH.render(message));
            assertEquals("No hay días laborables que coincidan en enero de 2027. Elige otro período u otro filtro "
                    + "de días laborables.", SPANISH.render(message));
            assertEquals(message, LocalizedMessage.of("export.ics.noMatches",
                    LocalizedValue.monthInSentence(YearMonth.of(2027, 1))));
        }

        @Test
        void unsupportedArgumentsAreRefused() {
            assertThrows(IllegalArgumentException.class, () -> LocalizedMessage.of("status.restored", 1.5));
            assertThrows(IllegalArgumentException.class,
                    () -> new LocalizedValue(LocalizedValue.Kind.DAY_NAME, LocalDate.of(2027, 1, 1)));
        }
    }

    @Nested
    class Dates {

        @Test
        void months() {
            YearMonth january = YearMonth.of(2027, 1);
            assertEquals("January 2027", ENGLISH.monthTitle(january));
            assertEquals("January 2027", ENGLISH.monthInSentence(january));
            assertEquals("Enero de 2027", SPANISH.monthTitle(january));
            assertEquals("enero de 2027", SPANISH.monthInSentence(january));
            assertEquals("January 0005", ENGLISH.monthTitle(YearMonth.of(5, 1)));
            assertEquals("Septiembre", SPANISH.standaloneMonthName(Month.SEPTEMBER));
            assertEquals("sept", SPANISH.shortMonthName(Month.SEPTEMBER));
        }

        @Test
        void weekdays() {
            List<String> english = new ArrayList<>();
            List<String> spanish = new ArrayList<>();
            List<String> compact = new ArrayList<>();
            for (DayOfWeek day : List.of(DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                    DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY)) {
                english.add(ENGLISH.shortDayName(day));
                spanish.add(SPANISH.shortDayName(day));
                compact.add(SPANISH.compactDayName(day));
            }
            assertEquals(List.of("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"), english);
            assertEquals(List.of("Dom", "Lun", "Mar", "Mié", "Jue", "Vie", "Sáb"), spanish);
            assertEquals(List.of("Do", "Lu", "Ma", "Mi", "Ju", "Vi", "Sá"), compact);
            assertEquals("Miércoles", SPANISH.standaloneDayName(DayOfWeek.WEDNESDAY));
            assertEquals("miércoles", SPANISH.dayName(DayOfWeek.WEDNESDAY));
        }

        @Test
        void englishNamesMatchTheJdk() {
            // The English bundle reproduces the names the application showed before RF-16.
            for (Month month : Month.values()) {
                assertEquals(month.getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH), ENGLISH.monthName(month));
                assertEquals(month.getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH),
                        ENGLISH.shortMonthName(month));
            }
            for (DayOfWeek day : DayOfWeek.values()) {
                assertEquals(day.getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH), ENGLISH.dayName(day));
                assertEquals(day.getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH), ENGLISH.shortDayName(day));
                assertEquals(ENGLISH.shortDayName(day).substring(0, 2), ENGLISH.compactDayName(day));
            }
        }

        @Test
        void fullDates() {
            LocalDate date = LocalDate.of(2027, 1, 27);
            assertEquals("Wednesday, January 27, 2027", ENGLISH.longDate(date));
            assertEquals("Miércoles, 27 de enero de 2027", SPANISH.longDate(date));
            assertEquals("Wednesday, Jan 27, 2027", ENGLISH.mediumDateInSentence(date));
            assertEquals("miércoles, 27 de enero de 2027", SPANISH.mediumDateInSentence(date));
        }

        @Test
        void weekRanges() {
            LocalDate sameMonth = LocalDate.of(2026, 12, 13);
            LocalDate otherMonth = LocalDate.of(2027, 1, 31);
            LocalDate otherYear = LocalDate.of(2026, 12, 27);
            assertEquals("Dec 13 \u2013 Dec 19, 2026", ENGLISH.weekRange(sameMonth));
            assertEquals("Jan 31 \u2013 Feb 6, 2027", ENGLISH.weekRange(otherMonth));
            assertEquals("Dec 27, 2026 \u2013 Jan 2, 2027", ENGLISH.weekRange(otherYear));
            assertEquals("13 \u2013 19 dic 2026", SPANISH.weekRange(sameMonth));
            assertEquals("31 ene \u2013 6 feb 2027", SPANISH.weekRange(otherMonth));
            assertEquals("27 dic 2026 \u2013 2 ene 2027", SPANISH.weekRange(otherYear));
            assertThrows(IllegalArgumentException.class, () -> ENGLISH.weekRange(LocalDate.of(2026, 12, 14)));
        }

        @Test
        void capitalizationIgnoresTheHostLocale() {
            // In Turkish, "i".toUpperCase() is a dotted capital I.
            assertEquals("Ir", SPANISH.capitalize("ir"));
            assertEquals("Ir", ENGLISH.capitalize("ir"));
        }
    }
}
