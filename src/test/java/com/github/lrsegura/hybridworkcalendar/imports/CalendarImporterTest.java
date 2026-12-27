package com.github.lrsegura.hybridworkcalendar.imports;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.TimeZone;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.github.lrsegura.hybridworkcalendar.domain.CalendarOverlay;
import com.github.lrsegura.hybridworkcalendar.domain.CompanyDayOff;
import com.github.lrsegura.hybridworkcalendar.domain.HolidayCalendar;
import com.github.lrsegura.hybridworkcalendar.domain.Horizons;
import com.github.lrsegura.hybridworkcalendar.export.CalendarExportRequest;
import com.github.lrsegura.hybridworkcalendar.export.EventCategory;
import com.github.lrsegura.hybridworkcalendar.export.ExportScope;
import com.github.lrsegura.hybridworkcalendar.export.ICalendarExportRequest;
import com.github.lrsegura.hybridworkcalendar.export.ICalendarExporter;
import com.github.lrsegura.hybridworkcalendar.export.WorkdayFilter;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedIOException;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;
import com.github.lrsegura.hybridworkcalendar.imports.CalendarImporter.RangeProblem;
import com.github.lrsegura.hybridworkcalendar.imports.ImportAnalysis.Candidate;
import com.github.lrsegura.hybridworkcalendar.imports.ImportAnalysis.SkippedEvent;

/** RF-21: which dates of a calendar are offered, and which events are refused rather than guessed. */
class CalendarImporterTest {

    private static final CalendarImporter IMPORTER = new CalendarImporter();

    @TempDir
    Path directory;

    private static String calendar(String... events) {
        return "BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//Synthetic//EN\r\n" + String.join("", events) + "END:VCALENDAR\r\n";
    }

    private static String event(String... lines) {
        return "BEGIN:VEVENT\r\n" + String.join("\r\n", lines) + "\r\nEND:VEVENT\r\n";
    }

    private static ImportAnalysis analyze(String text, int first, int last) {
        try {
            return IMPORTER.analyze(new ImportSource.PastedText(text), first, last, () -> false);
        } catch (IOException exception) {
            throw new AssertionError(exception);
        }
    }

    private static ImportAnalysis analyze(String text) {
        return analyze(text, 2027, 2027);
    }

    private static List<String> dates(ImportAnalysis analysis) {
        return analysis.candidates().stream().map(candidate -> candidate.date().toString()).toList();
    }

    private static List<SkipReason> reasons(ImportAnalysis analysis) {
        return analysis.skipped().stream().map(SkippedEvent::reason).toList();
    }

    private static String problem(String text) {
        return problem(new ImportSource.PastedText(text), 2027, 2027);
    }

    private static String problem(ImportSource source, int first, int last) {
        LocalizedIOException problem = assertThrows(LocalizedIOException.class,
                () -> IMPORTER.analyze(source, first, last, () -> false));
        return Messages.english().render(problem.localizedReason());
    }

    @Test
    @DisplayName("The synthetic file: fixed and movable days, a range with an exclusive end, and what is left out")
    void file() throws IOException {
        Path file = directory.resolve("sample.ics");
        try (InputStream input = CalendarImporterTest.class.getResourceAsStream("synthetic-holidays.ics")) {
            Files.write(file, input.readAllBytes());
        }
        ImportAnalysis analysis = IMPORTER.analyze(new ImportSource.LocalFile(file), 2027, 2028, () -> false);
        assertAll(
                () -> assertEquals(List.of(
                        new Candidate(LocalDate.of(2027, 1, 1), "Sample new year"),
                        new Candidate(LocalDate.of(2027, 1, 18), "Sample third Monday, moved"),
                        new Candidate(LocalDate.of(2027, 12, 23), "Sample closing days"),
                        new Candidate(LocalDate.of(2027, 12, 24), "Sample closing days"),
                        new Candidate(LocalDate.of(2028, 1, 1), "Sample new year"),
                        new Candidate(LocalDate.of(2028, 1, 17), "Sample third Monday, moved")), analysis.candidates()),
                () -> assertEquals(List.of(new SkippedEvent(40, "Sample meeting", SkipReason.TIMED),
                        new SkippedEvent(46, "Sample cancelled day", SkipReason.CANCELLED)), analysis.skipped()),
                () -> assertEquals(5, analysis.eventCount()),
                () -> assertEquals(2, analysis.limitedSeries()));
    }

    @Test
    @DisplayName("A file this application exported gives the same dates back, whatever they were")
    void ownExport() throws IOException {
        HolidayCalendar days = HolidayCalendar.of(List.of(new CompanyDayOff(LocalDate.of(2027, 12, 23), "Cierre; año, 2027"),
                new CompanyDayOff(LocalDate.of(2027, 12, 25), "")));
        Path file = directory.resolve("own.ics");
        try (OutputStream output = Files.newOutputStream(file)) {
            new ICalendarExporter().writeTo(ICalendarExportRequest.of(CalendarExportRequest.of(ExportScope.YEAR,
                    YearMonth.of(2027, 1), null, Horizons.EVERYTHING).withOverlay(new CalendarOverlay(days, Optional.empty()), false),
                    WorkdayFilter.ON_SITE_ONLY, Set.of(EventCategory.COMPANY_DAYS_OFF)), output);
        }
        assertEquals(List.of(new Candidate(LocalDate.of(2027, 12, 23), "Company day off: Cierre; año, 2027"),
                new Candidate(LocalDate.of(2027, 12, 25), "Company day off")),
                IMPORTER.analyze(new ImportSource.LocalFile(file), 2027, 2027, () -> false).candidates());
    }

    @Nested
    @DisplayName("Whole days")
    class WholeDays {

        @ParameterizedTest(name = "{0} {1}")
        @CsvSource(delimiter = '|', nullValues = "-", value = {
                "DTSTART;VALUE=DATE:20271224 | -                            | 2027-12-24",
                "DTSTART;VALUE=DATE:20271224 | DTEND;VALUE=DATE:20271225    | 2027-12-24",
                "DTSTART;VALUE=DATE:20271224 | DTEND;VALUE=DATE:20271227    | 2027-12-24 2027-12-25 2027-12-26",
                "DTSTART;VALUE=DATE:20270228 | DTEND;VALUE=DATE:20270302    | 2027-02-28 2027-03-01",
                "DTSTART;VALUE=DATE:20271224 | DURATION:P2D                 | 2027-12-24 2027-12-25",
                "dtstart;value=date:20270501 | duration:p1d                 | 2027-05-01",
                "DTSTART;VALUE=DATE:20270501 | DURATION:P1W                 | 2027-05-01 2027-05-02 2027-05-03 2027-05-04 2027-05-05 2027-05-06 2027-05-07"})
        @DisplayName("The end is exclusive; without an end or a duration an event is one day")
        void ranges(String start, String end, String expected) {
            ImportAnalysis analysis = analyze(calendar(end == null ? event("UID:a", start) : event("UID:a", start, end)));
            assertAll(() -> assertEquals(List.of(expected.split(" ")), dates(analysis)),
                    () -> assertEquals(List.of(), analysis.skipped()));
        }

        @ParameterizedTest
        @CsvSource(delimiter = '|', nullValues = "-", value = {
                "DTSTART:20270501T000000Z | DTEND:20270502T000000Z | TIMED",
                "DTSTART;TZID=Sample/Zone:20270501T000000 | - | TIMED",
                "DTSTART:20270501 | - | TIMED",
                "DTSTART;VALUE=DATE:20270230 | - | INVALID_START",
                "DTSTART;VALUE=DATE:2027-05-01 | - | INVALID_START",
                "DTSTART;VALUE=DATE:00000101 | - | INVALID_START",
                "SUMMARY:no start | - | INVALID_START",
                "DTSTART;VALUE=DATE:20270501 | DTEND;VALUE=DATE:20270501 | INVALID_END",
                "DTSTART;VALUE=DATE:20270501 | DTEND;VALUE=DATE:20270430 | INVALID_END",
                "DTSTART;VALUE=DATE:20270501 | DTEND:20270502T000000Z | INVALID_END",
                "DTSTART;VALUE=DATE:20270501 | DURATION:PT24H | INVALID_END",
                "DTSTART;VALUE=DATE:20270501 | DURATION:P0D | INVALID_END",
                "DTSTART;VALUE=DATE:20270501 | DURATION:-P1D | INVALID_END",
                "DTSTART;VALUE=DATE:20270501 | DTSTART;VALUE=DATE:20270502 | MALFORMED",
                "DTSTART;VALUE=DATE:20270501 | no colon here | MALFORMED"})
        @DisplayName("Events with a time, or whose dates are not certain, are skipped with the reason; the others stay")
        void skipped(String start, String second, SkipReason reason) {
            ImportAnalysis analysis = analyze(calendar(
                    second == null ? event("UID:a", start) : event("UID:a", start, second),
                    event("UID:b", "DTSTART;VALUE=DATE:20270601")));
            assertAll(() -> assertEquals(List.of(reason), reasons(analysis)),
                    () -> assertEquals(List.of("2027-06-01"), dates(analysis)));
        }

        @Test
        @DisplayName("Only the part of a range inside the years is offered, and the rest is counted")
        void clipping() {
            ImportAnalysis analysis = analyze(calendar(
                    event("UID:a", "DTSTART;VALUE=DATE:20261230", "DTEND;VALUE=DATE:20270103"),
                    event("UID:b", "DTSTART;VALUE=DATE:20271231", "DTEND;VALUE=DATE:20280102"),
                    event("UID:c", "DTSTART;VALUE=DATE:20250101")));
            assertAll(() -> assertEquals(List.of("2027-01-01", "2027-01-02", "2027-12-31"), dates(analysis)),
                    () -> assertEquals(4, analysis.datesOutside()));
        }

        @Test
        @DisplayName("The first and last supported years, and an event as long as all of them")
        void yearLimits() {
            String all = calendar(event("UID:a", "DTSTART;VALUE=DATE:00010101", "DTEND;VALUE=DATE:99991231"));
            assertAll(
                    () -> assertEquals(365, analyze(all, 1, 1).candidates().size()),
                    () -> assertEquals(364, analyze(all, 9999, 9999).candidates().size()),
                    () -> assertEquals(List.of("9999-12-31"), dates(analyze(calendar(
                            event("UID:a", "DTSTART;VALUE=DATE:99991231", "RRULE:FREQ=YEARLY")), 9990, 9999))));
        }

        @Test
        @DisplayName("The dates do not depend on the time zone or the language of the computer")
        void hostSettings() {
            String text = calendar(event("UID:a", "dtstart;value=date:20270101", "rrule:freq=yearly;byday=1fr;bymonth=1"));
            TimeZone zone = TimeZone.getDefault();
            Locale locale = Locale.getDefault();
            try {
                for (String id : List.of("Pacific/Kiritimati", "Pacific/Pago_Pago", "America/Havana")) {
                    TimeZone.setDefault(TimeZone.getTimeZone(id));
                    Locale.setDefault(Locale.forLanguageTag("tr-TR"));
                    assertEquals(List.of("2027-01-01"), dates(analyze(text)), id);
                }
            } finally {
                TimeZone.setDefault(zone);
                Locale.setDefault(locale);
            }
        }
    }

    @Nested
    @DisplayName("Recurrence")
    class Recurrence {

        @ParameterizedTest(name = "{0} {1}")
        @CsvSource(delimiter = '|', value = {
                // Worked out by hand from a calendar of 2027 to 2030.
                "20200101 | FREQ=YEARLY | 2027-01-01 2028-01-01 2029-01-01 2030-01-01",
                "20200229 | FREQ=YEARLY | 2028-02-29",
                "20230101 | FREQ=YEARLY;INTERVAL=3 | 2029-01-01",
                "20270101 | FREQ=YEARLY;COUNT=2 | 2027-01-01 2028-01-01",
                "20250101 | FREQ=YEARLY;COUNT=3 | 2027-01-01",
                "20270501 | FREQ=YEARLY;UNTIL=20290501 | 2027-05-01 2028-05-01 2029-05-01",
                "20270501 | FREQ=YEARLY;UNTIL=20290430 | 2027-05-01 2028-05-01",
                "20270118 | FREQ=YEARLY;BYMONTH=1;BYDAY=3MO | 2027-01-18 2028-01-17 2029-01-15 2030-01-21",
                "20270531 | FREQ=YEARLY;BYMONTH=5;BYDAY=-1MO | 2027-05-31 2028-05-29 2029-05-28 2030-05-27",
                "20271125 | FREQ=YEARLY;BYMONTH=11;BYDAY=TH;BYSETPOS=4 | 2027-11-25 2028-11-23 2029-11-22 2030-11-28",
                "20271225 | FREQ=YEARLY;BYMONTH=12;BYMONTHDAY=25;WKST=SU | 2027-12-25 2028-12-25 2029-12-25 2030-12-25",
                "20270228 | FREQ=YEARLY;BYMONTH=2;BYMONTHDAY=-1 | 2027-02-28 2028-02-29 2029-02-28 2030-02-28"})
        @DisplayName("Yearly rules by date, weekday of a month, count, last date and interval")
        void rules(String start, String rule, String expected) {
            assertEquals(List.of(expected.split(" ")),
                    dates(analyze(calendar(event("UID:a", "DTSTART;VALUE=DATE:" + start, "RRULE:" + rule)), 2027, 2030)));
        }

        @ParameterizedTest
        @ValueSource(strings = {"FREQ=MONTHLY", "FREQ=WEEKLY;BYDAY=FR", "FREQ=DAILY;COUNT=3", "FREQ=YEARLY;BYWEEKNO=20",
                "FREQ=YEARLY;BYYEARDAY=121", "FREQ=YEARLY;BYEASTER=0", "FREQ=YEARLY;COUNT=2;UNTIL=20300101", "BYMONTH=5",
                "FREQ=YEARLY;UNTIL=20300101T000000Z", "FREQ=YEARLY;INTERVAL=0", "FREQ=YEARLY;COUNT=0", "FREQ=YEARLY;", "",
                "FREQ=YEARLY;UNTIL=20200101", "FREQ=YEARLY;BYSETPOS=1", "FREQ=YEARLY;BYMONTH=13", "FREQ=YEARLY;BYDAY=0MO",
                "FREQ=YEARLY;BYMONTHDAY=1;BYDAY=1SA", "FREQ=YEARLY;FREQ=YEARLY"})
        @DisplayName("A rule that is not supported or not valid leaves out the event, its first date too")
        void unsupported(String rule) {
            ImportAnalysis analysis = analyze(calendar(event("UID:a", "DTSTART;VALUE=DATE:20270501", "RRULE:" + rule)));
            assertAll(() -> assertEquals(List.of(), analysis.candidates()),
                    () -> assertEquals(List.of(SkipReason.UNSUPPORTED_RECURRENCE), reasons(analysis)));
        }

        @Test
        @DisplayName("A start outside its own rule is undefined, so it is refused; several rules too")
        void uncertain() {
            assertAll(
                    () -> assertEquals(List.of(SkipReason.START_OUTSIDE_RULE), reasons(analyze(calendar(event("UID:a",
                            "DTSTART;VALUE=DATE:20270501", "RRULE:FREQ=YEARLY;BYMONTH=6;BYMONTHDAY=1"))))),
                    () -> assertEquals(List.of(SkipReason.UNSUPPORTED_RECURRENCE), reasons(analyze(calendar(event("UID:a",
                            "DTSTART;VALUE=DATE:20270501", "RRULE:FREQ=YEARLY", "RRULE:FREQ=YEARLY;INTERVAL=2"))))),
                    () -> assertEquals(List.of(SkipReason.UNSUPPORTED_RECURRENCE), reasons(analyze(calendar(event("UID:a",
                            "DTSTART;VALUE=DATE:20270501", "RRULE:FREQ=YEARLY", "EXRULE:FREQ=YEARLY;INTERVAL=2"))))));
        }

        @Test
        @DisplayName("Excluded and added dates; an occurrence that began the year before still reaches the first one")
        void exceptions() {
            ImportAnalysis analysis = analyze(calendar(event("UID:a", "DTSTART;VALUE=DATE:20201231",
                    "DTEND;VALUE=DATE:20210102", "RRULE:FREQ=YEARLY", "EXDATE;VALUE=DATE:20281231,20291231",
                    "RDATE;VALUE=DATE:20290601")), 2028, 2030);
            assertEquals(List.of("2028-01-01", "2029-06-01", "2029-06-02", "2030-12-31"), dates(analysis));
            assertEquals(List.of(SkipReason.UNSUPPORTED_EXCEPTION), reasons(analyze(calendar(event("UID:a",
                    "DTSTART;VALUE=DATE:20270501", "RRULE:FREQ=YEARLY", "EXDATE:20270501T000000Z")))));
        }

        @Test
        @DisplayName("One occurrence moved, another cancelled; the others keep the rule")
        void overrides() {
            String series = event("UID:a", "DTSTART;VALUE=DATE:20270501", "RRULE:FREQ=YEARLY", "SUMMARY:Series");
            ImportAnalysis analysis = analyze(calendar(
                    event("UID:a", "RECURRENCE-ID;VALUE=DATE:20280501", "DTSTART;VALUE=DATE:20280502", "SUMMARY:Moved"),
                    series,
                    event("UID:a", "RECURRENCE-ID;VALUE=DATE:20290501", "DTSTART;VALUE=DATE:20290501", "STATUS:CANCELLED")), 2027, 2030);
            assertAll(
                    () -> assertEquals(List.of(new Candidate(LocalDate.of(2027, 5, 1), "Series"),
                            new Candidate(LocalDate.of(2028, 5, 2), "Moved"),
                            new Candidate(LocalDate.of(2030, 5, 1), "Series")), analysis.candidates()),
                    () -> assertEquals(List.of(SkipReason.CANCELLED), reasons(analysis)));
        }

        @ParameterizedTest
        @ValueSource(strings = {
                "RECURRENCE-ID;VALUE=DATE;RANGE=THISANDFUTURE:20280501|DTSTART;VALUE=DATE:20280502",
                "RECURRENCE-ID:20280501T000000Z|DTSTART;VALUE=DATE:20280502",
                "RECURRENCE-ID;VALUE=DATE:20280502|DTSTART;VALUE=DATE:20280503",
                "RECURRENCE-ID;VALUE=DATE:20280501|DTSTART:20280501T100000Z"})
        @DisplayName("A change that is not supported makes the whole series uncertain")
        void unsupportedOverride(String change) {
            ImportAnalysis analysis = analyze(calendar(
                    event("UID:a", "DTSTART;VALUE=DATE:20270501", "RRULE:FREQ=YEARLY"),
                    event(("UID:a|" + change).split("\\|"))), 2027, 2030);
            assertAll(() -> assertEquals(List.of(), analysis.candidates()),
                    () -> assertEquals(List.of(SkipReason.UNSUPPORTED_OVERRIDE, SkipReason.UNSUPPORTED_OVERRIDE), reasons(analysis)));
        }

        @Test
        @DisplayName("A change without its series, and different events with one identifier, offer nothing")
        void unrelated() {
            assertEquals(List.of(SkipReason.MISSING_SERIES), reasons(analyze(calendar(event("UID:a",
                    "RECURRENCE-ID;VALUE=DATE:20270501", "DTSTART;VALUE=DATE:20270502")))));
            assertEquals(List.of(SkipReason.AMBIGUOUS, SkipReason.AMBIGUOUS), reasons(analyze(calendar(
                    event("UID:a", "DTSTART;VALUE=DATE:20270501"), event("UID:a", "DTSTART;VALUE=DATE:20270502")))));
        }
    }

    @Nested
    @DisplayName("Text")
    class Text {

        @Test
        @DisplayName("Repeated dates count once; other names of a date stay, in the order of the calendar")
        void repeated() {
            String day = event("UID:a", "DTSTART;VALUE=DATE:20270501", "SUMMARY:Zeta");
            ImportAnalysis analysis = analyze(calendar(day, day,
                    event("DTSTART;VALUE=DATE:20270501", "SUMMARY:Zeta"),
                    event("UID:c", "DTSTART;VALUE=DATE:20270501", "SUMMARY:Alpha")));
            assertAll(
                    () -> assertEquals(List.of("Zeta", "Alpha"), analysis.candidates().stream()
                            .map(candidate -> candidate.name().display()).toList()),
                    () -> assertEquals(2, analysis.repeatedDates()));
        }

        @Test
        @DisplayName("Folds in the middle of a character, escapes, quoted parameters, accents and a byte order mark")
        void unfolding() throws IOException {
            byte[] name = "Día de la España, ñandú".getBytes(StandardCharsets.UTF_8);
            java.io.ByteArrayOutputStream text = new java.io.ByteArrayOutputStream();
            text.writeBytes(new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});
            text.writeBytes("BEGIN:VCALENDAR\nVERSION:2.0\n\nBEGIN:VEVENT\nDTSTART;X-A=\"a:b;c\";VALUE=DATE:2027\n\t0501\nSUMMARY:"
                    .getBytes(StandardCharsets.UTF_8));
            // The second byte of the first accent begins the next line.
            text.write(name, 0, 2);
            text.writeBytes("\r\n ".getBytes(StandardCharsets.UTF_8));
            text.write(name, 2, name.length - 2);
            text.writeBytes("\\; a\\\\b\\nc\nEND:VEVENT\nEND:VCALENDAR".getBytes(StandardCharsets.UTF_8));
            Path file = Files.write(directory.resolve("folded.ics"), text.toByteArray());
            ImportAnalysis analysis = IMPORTER.analyze(new ImportSource.LocalFile(file), 2027, 2027, () -> false);
            assertEquals(List.of(new Candidate(LocalDate.of(2027, 5, 1), "Día de la España, ñandú; a\\b\nc")), analysis.candidates());
        }

        @Test
        @DisplayName("Several calendars; a cancellation as a whole offers nothing")
        void severalCalendars() {
            String cancelled = calendar(event("UID:b", "DTSTART;VALUE=DATE:20270601"))
                    .replace("END:VCALENDAR", "METHOD:CANCEL\r\nEND:VCALENDAR");
            ImportAnalysis analysis = analyze(calendar(event("UID:a", "DTSTART;VALUE=DATE:20270501")) + cancelled);
            assertAll(() -> assertEquals(List.of("2027-05-01"), dates(analysis)),
                    () -> assertEquals(List.of(SkipReason.CANCELLED), reasons(analysis)));
        }

        @Test
        @DisplayName("A text that is not a whole calendar is refused entirely, with the reason")
        void refused() throws IOException {
            String day = event("UID:a", "DTSTART;VALUE=DATE:20270501");
            Path binary = Files.write(directory.resolve("binary.ics"), new byte[] {'B', 'E', (byte) 0xFF, (byte) 0xFE, 0});
            assertAll(
                    () -> assertEquals("it has no calendar", problem(" \r\n ")),
                    () -> assertEquals("line 1 is not part of an iCalendar text", problem("<html></html>")),
                    () -> assertEquals("line 1 is not part of an iCalendar text", problem(day)),
                    () -> assertEquals("it is cut short", problem("BEGIN:VCALENDAR\r\n" + day)),
                    () -> assertEquals("its structure is broken at line 6",
                            problem(calendar("BEGIN:VEVENT\r\nDTSTART;VALUE=DATE:20270501\r\n"))),
                    () -> assertEquals("line 2 declares a version or a calendar system that is not supported",
                            problem(calendar(day).replace("VERSION:2.0", "VERSION:1.0"))),
                    () -> assertEquals("line 1 is not valid UTF-8 text", problem(new ImportSource.LocalFile(binary), 2027, 2027)),
                    () -> assertEquals("the text has characters that are not valid", problem("BEGIN:\uD83C")),
                    () -> assertTrue(problem(new ImportSource.LocalFile(directory), 2027, 2027).startsWith("not a file: ")),
                    () -> assertThrows(NoSuchFileException.class, () -> IMPORTER.analyze(
                            new ImportSource.LocalFile(directory.resolve("missing.ics")), 2027, 2027, () -> false)));
        }

        @Test
        @DisplayName("Neither the source nor the outcome shows the user's text or path when logged")
        void nothingPersonalInLogs() {
            ImportAnalysis analysis = analyze(calendar(event("UID:a", "DTSTART;VALUE=DATE:20270501", "SUMMARY:Secret")));
            String logged = analysis + " " + new ImportSource.PastedText("Secret") + " " + new ImportSource.LocalFile(Path.of("Secret"));
            assertFalse(logged.contains("Secret") || logged.contains("2027"), logged);
        }
    }

    @Nested
    @DisplayName("Limits")
    class Limits {

        @Test
        @DisplayName("At most ten supported years, in order")
        void years() {
            assertAll(
                    () -> assertEquals(Optional.empty(), CalendarImporter.rangeProblem(2027, 2036)),
                    () -> assertEquals(Optional.of(RangeProblem.TOO_LONG), CalendarImporter.rangeProblem(2027, 2037)),
                    () -> assertEquals(Optional.of(RangeProblem.REVERSED), CalendarImporter.rangeProblem(2027, 2026)),
                    () -> assertEquals(Optional.of(RangeProblem.UNSUPPORTED_YEAR), CalendarImporter.rangeProblem(0, 1)),
                    () -> assertEquals(Optional.of(RangeProblem.UNSUPPORTED_YEAR), CalendarImporter.rangeProblem(9999, 10000)),
                    () -> assertThrows(IllegalArgumentException.class, () -> IMPORTER.analyze(
                            new ImportSource.PastedText(calendar()), 2027, 2037, () -> false)));
        }

        @Test
        @DisplayName("The size is measured in bytes: the limit is read, and one more is refused")
        void size() throws IOException {
            String start = "BEGIN:VCALENDAR\nX-A:";
            String end = "\nEND:VCALENDAR\n";
            int room = CalendarImporter.MAX_BYTES - start.length() - end.length();
            String accents = "ñ".repeat(room / 2) + "x".repeat(room % 2);
            Path file = Files.writeString(directory.resolve("large.ics"), start + accents + "x" + end);
            assertAll(
                    () -> assertEquals(0, analyze(start + accents + end).eventCount()),
                    () -> assertEquals("it is larger than 2 MB", problem(start + accents + "x" + end)),
                    () -> assertEquals("it is larger than 2 MB", problem(new ImportSource.LocalFile(file), 2027, 2027)));
        }

        @Test
        @DisplayName("Ten thousand events are read and one more is refused; so are too many dates")
        void counts() {
            List<String> events = IntStream.rangeClosed(1, CalendarImporter.MAX_EVENTS + 1)
                    .mapToObj(number -> event("DTSTART;VALUE=DATE:" + (2020 + number % 5) + "0501", "SUMMARY:" + number)).toList();
            String many = IntStream.range(0, 7).mapToObj(number -> event("DTSTART;VALUE=DATE:20200101",
                    "DTEND;VALUE=DATE:20300101", "SUMMARY:" + number)).collect(Collectors.joining());
            assertAll(
                    () -> assertEquals(10_000, analyze(calendar(String.join("", events.subList(0, 10_000))), 2020, 2024).candidates().size()),
                    () -> assertEquals("it has more than 10000 events", problem(calendar(events.toArray(String[]::new)))),
                    () -> assertEquals("it has more than 20000 dates in these years; choose fewer years",
                            problem(new ImportSource.PastedText(calendar(many)), 2020, 2029)));
        }

        @Test
        @DisplayName("A hostile calendar ends soon with a reason, and rules from the first year cost nothing")
        void hostile() {
            String costly = event("DTSTART;VALUE=DATE:00010101", "RRULE:FREQ=YEARLY;COUNT=999999999;BYDAY=MO,TU,WE,TH,FR,SA,SU");
            String cheap = event("DTSTART;VALUE=DATE:00010101", "RRULE:FREQ=YEARLY", "SUMMARY:Old");
            assertTimeoutPreemptively(Duration.ofSeconds(20), () -> assertAll(
                    () -> assertEquals("its events and repetitions are too many to read",
                            problem(calendar(costly.repeat(500)))),
                    () -> assertEquals(9_999, analyze(calendar(cheap.repeat(10_000))).repeatedDates())));
        }

        @Test
        @DisplayName("A cancelled analysis stops")
        void cancelled() {
            String[] events = new String[2000];
            Arrays.fill(events, event("DTSTART;VALUE=DATE:" + Year.of(2027) + "0101", "DTEND;VALUE=DATE:20280101"));
            int[] asked = new int[1];
            assertThrows(InterruptedIOException.class, () -> IMPORTER.analyze(new ImportSource.PastedText(calendar(events)),
                    2027, 2027, () -> ++asked[0] > 3));
            assertEquals(4, asked[0]);
        }
    }
}
