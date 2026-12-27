package com.github.lrsegura.hybridworkcalendar.export;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.Year;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.FontMappers;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.github.lrsegura.hybridworkcalendar.domain.Horizons;
import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.export.PdfWords.Word;

/**
 * The exported documents as a reader finds them: PDFBox opens each one, and the tests read its
 * page, its text with the font, size and position of each piece, and the colors of the rendered
 * page. Expected classifications come from worked examples and from {@link WorkSchedule}, never
 * from the renderer.
 */
class PdfCalendarExporterTest {

    private static final float A4_LONG_SIDE = 841.89f;
    private static final float A4_SHORT_SIDE = 595.28f;
    private static final float MARGIN = 28.35f;
    private static final float RENDER_SCALE = 2;
    /** Height of capitals and digits in Helvetica, as a fraction of the font size. */
    private static final float HELVETICA_CAP_HEIGHT = 0.718f;

    private static final WorkSchedule WEEKLY_3X1 = new WorkSchedule(LocalDate.of(2027, 1, 3), 3, 1);
    private static final WorkSchedule WEDNESDAY_EVERY_FOUR_WEEKS =
            WorkSchedule.singleDayEveryFourWeeks(LocalDate.of(2026, 11, 29), DayOfWeek.WEDNESDAY);

    private static final int REMOTE_COLOR = 0xDDF2E4;
    private static final int ON_SITE_COLOR = 0xFFE7C2;
    private static final int NON_WORKING_COLOR = 0xEDF0F3;
    private static final int WHITE = 0xFFFFFF;

    private static final List<String> WEEKDAYS =
            List.of("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday");
    private static final List<String> SHORT_WEEKDAYS = List.of("Su", "Mo", "Tu", "We", "Th", "Fr", "Sa");

    /** Weekly cycles from 1x1 to 52x52, and the single-day schedule on every working day. */
    static Stream<Arguments> schedules() {
        List<Arguments> schedules = new ArrayList<>(List.of(
                Arguments.of("3x1", WEEKLY_3X1),
                Arguments.of("2x2", new WorkSchedule(LocalDate.of(2026, 12, 27), 2, 2)),
                Arguments.of("1x1", new WorkSchedule(LocalDate.of(2025, 6, 1), 1, 1)),
                Arguments.of("5x3", new WorkSchedule(LocalDate.of(2025, 3, 2), 5, 3)),
                Arguments.of("52x52", new WorkSchedule(LocalDate.of(2026, 1, 4), 52, 52))));
        for (DayOfWeek day : List.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)) {
            schedules.add(Arguments.of(day + " every 4 weeks",
                    WorkSchedule.singleDayEveryFourWeeks(LocalDate.of(2026, 11, 29), day)));
        }
        return schedules.stream();
    }

    /** Every schedule with months before and after its reference, across a year boundary. */
    static Stream<Arguments> schedulesAndMonths() {
        return schedules().flatMap(schedule -> Stream.of("2025-05", "2026-12", "2027-01", "2028-02")
                .map(month -> Arguments.of(schedule.get()[0], schedule.get()[1], YearMonth.parse(month))));
    }

    static Stream<Arguments> schedulesAndYears() {
        return schedules().flatMap(schedule -> Stream.of(2026, 2027)
                .map(year -> Arguments.of(schedule.get()[0], schedule.get()[1], Year.of(year))));
    }

    @Nested
    @DisplayName("Document")
    class Document {

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"month", "year"})
        @DisplayName("One A4 landscape page, without rotation, whose crop box is the page")
        void oneLandscapePage(String scope) throws IOException {
            CalendarExportRequest request = scope.equals("month")
                    ? CalendarExportRequest.forMonth(YearMonth.of(2027, 1), WEEKLY_3X1, Horizons.EVERYTHING)
                    : CalendarExportRequest.forYear(Year.of(2027), WEEKLY_3X1, Horizons.EVERYTHING);
            try (PDDocument document = Loader.loadPDF(render(request))) {
                PDPage page = document.getPage(0);
                PDRectangle mediaBox = page.getMediaBox();
                assertAll(
                        () -> assertEquals(1, document.getNumberOfPages()),
                        () -> assertEquals(A4_LONG_SIDE, mediaBox.getWidth(), 0.01f),
                        () -> assertEquals(A4_SHORT_SIDE, mediaBox.getHeight(), 0.01f),
                        () -> assertEquals(0, page.getRotation()),
                        () -> assertEquals(mediaBox.getWidth(), page.getCropBox().getWidth(), 0.001f),
                        () -> assertEquals(mediaBox.getHeight(), page.getCropBox().getHeight(), 0.001f));
            }
        }

        @Test
        @DisplayName("The metadata are the title and the application name, and nothing personal")
        void metadata() throws IOException {
            try (PDDocument document = Loader.loadPDF(render(CalendarExportRequest.forMonth(YearMonth.of(2027, 1), WEEKLY_3X1, Horizons.EVERYTHING)))) {
                PDDocumentInformation information = document.getDocumentInformation();
                assertAll(
                        () -> assertEquals("Hybrid Work Calendar - January 2027", information.getTitle()),
                        () -> assertEquals("Hybrid Work Calendar", information.getCreator()),
                        () -> assertNull(information.getAuthor()),
                        () -> assertNull(information.getCreationDate(), "the document does not depend on when it was made"),
                        () -> assertEquals(Set.of(COSName.TITLE, COSName.CREATOR), information.getCOSObject().keySet()));
            }
            try (PDDocument document = Loader.loadPDF(render(CalendarExportRequest.forYear(Year.of(2027), WEEKLY_3X1, Horizons.EVERYTHING)))) {
                assertEquals("Hybrid Work Calendar - 2027", document.getDocumentInformation().getTitle());
            }
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"month", "year"})
        @DisplayName("Real, selectable text with the title, the schedule and the legend; no images")
        void realText(String scope) throws IOException {
            boolean month = scope.equals("month");
            CalendarExportRequest request = month
                    ? CalendarExportRequest.forMonth(YearMonth.of(2027, 1), WEEKLY_3X1, Horizons.EVERYTHING)
                    : CalendarExportRequest.forYear(Year.of(2027), WEEKLY_3X1, Horizons.EVERYTHING);
            try (PDDocument document = Loader.loadPDF(render(request))) {
                String text = new PDFTextStripper().getText(document);
                List<String> expected = new ArrayList<>(List.of(month ? "January 2027" : "2027", "Hybrid Work Calendar",
                        "Weekly cycle: 3 remote weeks + 1 on-site week, repeating",
                        "Reference: week starting Sunday 2027-01-03, the first on-site week of the cycle",
                        "Non-working day (Saturday and Sunday)"));
                expected.addAll(month ? List.of("Remote", "On-site") : List.of("Remote (R)", "On-site (O)"));
                for (String line : expected) {
                    assertTrue(text.contains(line), () -> "Missing \"" + line + "\" in:\n" + text);
                }
                assertFalse(document.getPage(0).getResources().getXObjectNames().iterator().hasNext(),
                        "drawn with vector shapes and text, not an image");
            }
        }

        @Test
        @DisplayName("The single-day schedule is described by its weekday, recurrence and reference dates")
        void singleDayDescription() throws IOException {
            try (PDDocument document = Loader.loadPDF(render(
                    CalendarExportRequest.forMonth(YearMonth.of(2026, 12), WEDNESDAY_EVERY_FOUR_WEEKS, Horizons.EVERYTHING)))) {
                String text = new PDFTextStripper().getText(document);
                assertAll(
                        () -> assertTrue(text.contains("One on-site day every 4 weeks: Wednesday; every other working day is remote"), text),
                        () -> assertTrue(text.contains("Reference: on-site on Wednesday 2026-12-02 (week starting Sunday 2026-11-29), then every 28 days"), text),
                        () -> assertFalse(text.toLowerCase(Locale.ROOT).contains("month"), "never one day per calendar month"));
            }
        }

        @ParameterizedTest(name = "{0} {2}")
        @MethodSource("com.github.lrsegura.hybridworkcalendar.export.PdfCalendarExporterTest#schedulesAndYears")
        @DisplayName("Every text, the longest descriptions included, stays within the 10 mm margins")
        void withinMargins(String name, WorkSchedule schedule, Year year) throws IOException {
            for (CalendarExportRequest request : List.of(CalendarExportRequest.forYear(year, schedule, Horizons.EVERYTHING),
                    CalendarExportRequest.forMonth(year.atMonth(Month.SEPTEMBER), schedule, Horizons.EVERYTHING))) {
                try (PDDocument document = Loader.loadPDF(render(request))) {
                    for (Word word : PdfWords.of(document)) {
                        assertTrue(word.x() >= MARGIN - 0.01f && word.right() <= A4_LONG_SIDE - MARGIN + 0.01f
                                && word.baseline() - HELVETICA_CAP_HEIGHT * word.size() >= MARGIN - 0.01f
                                && word.baseline() <= A4_SHORT_SIDE - MARGIN + 0.01f, () -> request + ": " + word);
                    }
                }
            }
        }

        @ParameterizedTest(name = "{0} {2}")
        @MethodSource("com.github.lrsegura.hybridworkcalendar.export.PdfCalendarExporterTest#schedulesAndYears")
        @DisplayName("No text overlaps another: numbers, labels, marks, headings and legend all stand apart")
        void noOverlappingText(String name, WorkSchedule schedule, Year year) throws IOException {
            for (CalendarExportRequest request : List.of(CalendarExportRequest.forYear(year, schedule, Horizons.EVERYTHING),
                    CalendarExportRequest.forMonth(year.atMonth(Month.FEBRUARY), schedule, Horizons.EVERYTHING))) {
                try (PDDocument document = Loader.loadPDF(render(request))) {
                    List<Word> words = PdfWords.of(document);
                    for (int first = 0; first < words.size(); first++) {
                        for (int second = first + 1; second < words.size(); second++) {
                            Word one = words.get(first);
                            Word other = words.get(second);
                            boolean apart = one.right() <= other.x() || other.right() <= one.x()
                                    || one.baseline() <= other.baseline() - HELVETICA_CAP_HEIGHT * other.size()
                                    || other.baseline() <= one.baseline() - HELVETICA_CAP_HEIGHT * one.size();
                            assertTrue(apart, () -> request + ": " + one + " overlaps " + other);
                        }
                    }
                }
            }
        }

        @Test
        @DisplayName("The output stream is left open, and the document reads no system font")
        void streamLeftOpenWithoutSystemFonts() throws IOException {
            boolean[] closed = {false};
            ByteArrayOutputStream output = new ByteArrayOutputStream() {
                @Override
                public void close() {
                    closed[0] = true;
                }
            };
            new PdfCalendarExporter().writeTo(CalendarExportRequest.forMonth(YearMonth.of(2027, 1), WEEKLY_3X1, Horizons.EVERYTHING), output);
            assertAll(
                    () -> assertFalse(closed[0]),
                    () -> assertTrue(output.size() > 0),
                    // PDFBox's default mapper would scan the installed fonts and write a cache file.
                    () -> assertInstanceOf(BundledFontMapper.class, FontMappers.instance()));
        }
    }

    @Nested
    @DisplayName("Monthly document")
    class Monthly {

        @Test
        @DisplayName("Worked example: 3x1 from Sunday 2027-01-03 in January 2027")
        void weeklyWorkedExample() throws IOException {
            Map<Integer, String> labels = monthlyLabels(CalendarExportRequest.forMonth(YearMonth.of(2027, 1), WEEKLY_3X1, Horizons.EVERYTHING));
            assertAll(
                    () -> IntStream.rangeClosed(4, 8).forEach(day -> assertEquals("On-site", labels.get(day), "January " + day)),
                    () -> IntStream.rangeClosed(11, 15).forEach(day -> assertEquals("Remote", labels.get(day), "January " + day)),
                    () -> assertEquals("Non-working day", labels.get(9)),
                    () -> assertEquals("Non-working day", labels.get(10)),
                    // Before the reference: the cycle has not started.
                    () -> assertEquals("", labels.get(1)),
                    // Three remote weeks follow the on-site week; the next one starts on Sunday 31.
                    () -> IntStream.of(18, 19, 20, 21, 22, 25, 26, 27, 28, 29).forEach(day ->
                            assertEquals("Remote", labels.get(day), "January " + day)),
                    () -> assertEquals("Non-working day", labels.get(31)),
                    () -> assertEquals(31, labels.size()));
        }

        @Test
        @DisplayName("Worked example: Wednesday every four weeks from 2026-12-02, in December 2026 and January 2027")
        void singleDayWorkedExample() throws IOException {
            Map<Integer, String> december = monthlyLabels(
                    CalendarExportRequest.forMonth(YearMonth.of(2026, 12), WEDNESDAY_EVERY_FOUR_WEEKS, Horizons.EVERYTHING));
            Map<Integer, String> january = monthlyLabels(
                    CalendarExportRequest.forMonth(YearMonth.of(2027, 1), WEDNESDAY_EVERY_FOUR_WEEKS, Horizons.EVERYTHING));
            assertAll(
                    () -> assertEquals(List.of(2, 30), daysLabeled(december, "On-site")),
                    () -> assertEquals(List.of(27), daysLabeled(january, "On-site")),
                    () -> assertEquals(21, daysLabeled(december, "Remote").size()),
                    () -> assertEquals(8, daysLabeled(december, "Non-working day").size()));
        }

        @ParameterizedTest(name = "{0} {2}")
        @MethodSource("com.github.lrsegura.hybridworkcalendar.export.PdfCalendarExporterTest#schedulesAndMonths")
        @DisplayName("Every date is labeled as the schedule classifies it, and weekends are non-working days")
        void parityWithSchedule(String name, WorkSchedule schedule, YearMonth month) throws IOException {
            Map<Integer, String> labels = monthlyLabels(CalendarExportRequest.forMonth(month, schedule, Horizons.EVERYTHING));
            assertEquals(month.lengthOfMonth(), labels.size());
            for (int day = 1; day <= month.lengthOfMonth(); day++) {
                assertEquals(expectedLabel(month.atDay(day), schedule), labels.get(day), month.atDay(day).toString());
            }
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"2024-02", "2023-02", "2026-02", "2021-05", "2027-01", "2027-10"})
        @DisplayName("Each date of the month once, under its weekday and in its week; adjacent months stay blank")
        void datesInTheirSlots(String value) throws IOException {
            YearMonth month = YearMonth.parse(value);
            try (PDDocument document = Loader.loadPDF(render(CalendarExportRequest.forMonth(month, WEEKLY_3X1, Horizons.EVERYTHING)))) {
                List<Word> words = PdfWords.of(document);
                List<Word> headings = PdfWords.matching(words, word -> WEEKDAYS.contains(word.text()));
                assertEquals(WEEKDAYS, headings.stream().sorted(Comparator.comparing(Word::x)).map(Word::text).toList(),
                        "Sunday to Saturday, left to right");
                List<Word> numbers = monthlyNumbers(words);
                assertEquals(IntStream.rangeClosed(1, month.lengthOfMonth()).boxed().toList(),
                        numbers.stream().map(word -> Integer.parseInt(word.text())).sorted().toList(),
                        "every date once, no date of another month");
                List<Float> rowBaselines = new ArrayList<>(new TreeSet<>(numbers.stream().map(Word::baseline).toList()));
                int firstColumn = month.atDay(1).getDayOfWeek().getValue() % 7;
                for (Word number : numbers) {
                    LocalDate date = month.atDay(Integer.parseInt(number.text()));
                    assertEquals(date.getDayOfWeek().getValue() % 7, column(headings, number.x()), date.toString());
                    assertEquals((date.getDayOfMonth() - 1 + firstColumn) / 7, rowBaselines.indexOf(number.baseline()),
                            date.toString());
                }
                if (value.equals("2024-02")) {
                    assertEquals(DayOfWeek.THURSDAY.getValue(), column(headings,
                            numbers.stream().filter(word -> word.text().equals("29")).findFirst().orElseThrow().x()));
                }
                if (value.equals("2021-05")) {
                    assertEquals(6, rowBaselines.size(), "May 2021 spans six weeks");
                }
            }
        }

        @Test
        @DisplayName("The rendered cells: work-mode colors behind each date, white blank slots, gray weekends")
        void renderedColors() throws IOException {
            YearMonth month = YearMonth.of(2027, 1);
            try (PDDocument document = Loader.loadPDF(render(CalendarExportRequest.forMonth(month, WEEKLY_3X1, Horizons.EVERYTHING)))) {
                BufferedImage page = renderPage(document);
                List<Word> words = PdfWords.of(document);
                List<Word> headings = PdfWords.matching(words, word -> WEEKDAYS.contains(word.text()));
                List<Word> numbers = monthlyNumbers(words);
                for (Word number : numbers) {
                    LocalDate date = month.atDay(Integer.parseInt(number.text()));
                    assertEquals(expectedColor(date, WEEKLY_3X1), color(page, number.x() + 40, number.baseline() - 4),
                            date.toString());
                }
                // The first week holds only Friday 1 and Saturday 2; Sunday to Thursday are blank.
                float firstRow = numbers.stream().filter(word -> word.text().equals("1")).findFirst().orElseThrow().baseline();
                for (int column = 0; column < 5; column++) {
                    assertEquals(WHITE, color(page, headings.get(column).centerX(), firstRow - 4), "blank slot " + column);
                }
            }
        }

        @Test
        @DisplayName("Readable sizes: day numbers of 16 pt, labels of 10 pt, headings of 11 pt")
        void readableSizes() throws IOException {
            try (PDDocument document = Loader.loadPDF(render(CalendarExportRequest.forMonth(YearMonth.of(2027, 1), WEEKLY_3X1, Horizons.EVERYTHING)))) {
                List<Word> words = PdfWords.of(document);
                assertAll(
                        () -> assertTrue(monthlyNumbers(words).stream().allMatch(word -> word.size() >= 13)),
                        () -> assertTrue(PdfWords.matching(words, word -> isModeLabel(word.text()))
                                .stream().allMatch(word -> word.size() >= 9)),
                        () -> assertTrue(PdfWords.matching(words, word -> WEEKDAYS.contains(word.text()))
                                .stream().allMatch(word -> word.size() >= 9)));
            }
        }
    }

    @Nested
    @DisplayName("Annual document")
    class Annual {

        @Test
        @DisplayName("January to December, four columns by three rows, in reading order")
        void monthsInReadingOrder() throws IOException {
            try (PDDocument document = Loader.loadPDF(render(CalendarExportRequest.forYear(Year.of(2027), WEEKLY_3X1, Horizons.EVERYTHING)))) {
                List<Word> headings = monthHeadings(PdfWords.of(document));
                assertEquals(12, headings.size());
                List<Word> readingOrder = headings.stream()
                        .sorted(Comparator.comparing(Word::baseline).thenComparing(Word::x)).toList();
                assertEquals(monthNames(), readingOrder.stream().map(Word::text).toList());
                assertAll(
                        () -> assertEquals(4, headings.stream().map(Word::x).distinct().count(), "four aligned columns"),
                        () -> assertEquals(3, headings.stream().map(Word::baseline).distinct().count(), "three aligned rows"));
            }
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(ints = {2024, 2027, 2100, 2000})
        @DisplayName("Each real date of the year once, in its month and under its weekday (365 or 366)")
        void everyDateOnce(int value) throws IOException {
            Year year = Year.of(value);
            Map<LocalDate, AnnualDay> days = annualDays(CalendarExportRequest.forYear(year, WEEKLY_3X1, Horizons.EVERYTHING), year);
            assertEquals(year.length(), days.size());
            assertEquals(year.isLeap(), days.keySet().stream()
                    .anyMatch(date -> date.getMonth() == Month.FEBRUARY && date.getDayOfMonth() == 29), "February 29");
            for (Map.Entry<LocalDate, AnnualDay> entry : days.entrySet()) {
                assertEquals(entry.getKey().getDayOfWeek().getValue() % 7, entry.getValue().column(), entry.getKey().toString());
            }
        }

        @ParameterizedTest(name = "{0} {2}")
        @MethodSource("com.github.lrsegura.hybridworkcalendar.export.PdfCalendarExporterTest#schedulesAndYears")
        @DisplayName("Working days carry R or O as the schedule classifies them; weekends carry no mark")
        void marksMatchSchedule(String name, WorkSchedule schedule, Year year) throws IOException {
            Map<LocalDate, AnnualDay> days = annualDays(CalendarExportRequest.forYear(year, schedule, Horizons.EVERYTHING), year);
            for (Map.Entry<LocalDate, AnnualDay> entry : days.entrySet()) {
                LocalDate date = entry.getKey();
                String expected = switch (expectedLabel(date, schedule)) {
                    case "On-site" -> "O";
                    case "Remote" -> "R";
                    default -> null;
                };
                assertEquals(expected, entry.getValue().mark(), date.toString());
            }
        }

        @Test
        @DisplayName("Worked examples: Wednesday every four weeks in 2026 and 2027, and 3x1 in January 2027")
        void workedExamples() throws IOException {
            Map<LocalDate, AnnualDay> singleDay2026 = annualDays(
                    CalendarExportRequest.forYear(Year.of(2026), WEDNESDAY_EVERY_FOUR_WEEKS, Horizons.EVERYTHING), Year.of(2026));
            Map<LocalDate, AnnualDay> singleDay2027 = annualDays(
                    CalendarExportRequest.forYear(Year.of(2027), WEDNESDAY_EVERY_FOUR_WEEKS, Horizons.EVERYTHING), Year.of(2027));
            Map<LocalDate, AnnualDay> weekly2027 = annualDays(
                    CalendarExportRequest.forYear(Year.of(2027), WEEKLY_3X1, Horizons.EVERYTHING), Year.of(2027));
            assertAll(
                    () -> assertEquals("O", singleDay2026.get(LocalDate.of(2026, 12, 2)).mark()),
                    () -> assertEquals("O", singleDay2026.get(LocalDate.of(2026, 12, 30)).mark()),
                    () -> assertEquals("R", singleDay2026.get(LocalDate.of(2026, 12, 16)).mark()),
                    () -> assertEquals("O", singleDay2027.get(LocalDate.of(2027, 1, 27)).mark()),
                    () -> assertEquals(13, singleDay2027.values().stream().filter(day -> "O".equals(day.mark())).count(),
                            "every 28 days, not once per calendar month"),
                    () -> IntStream.rangeClosed(4, 8).forEach(day ->
                            assertEquals("O", weekly2027.get(LocalDate.of(2027, 1, day)).mark(), "January " + day)),
                    () -> IntStream.rangeClosed(11, 15).forEach(day ->
                            assertEquals("R", weekly2027.get(LocalDate.of(2027, 1, day)).mark(), "January " + day)),
                    () -> assertNull(weekly2027.get(LocalDate.of(2027, 1, 9)).mark()));
        }

        @Test
        @DisplayName("The monthly and annual documents agree on every date of January 2027")
        void agreesWithMonthly() throws IOException {
            Map<Integer, String> monthly = monthlyLabels(CalendarExportRequest.forMonth(YearMonth.of(2027, 1), WEEKLY_3X1, Horizons.EVERYTHING));
            Map<LocalDate, AnnualDay> annual = annualDays(CalendarExportRequest.forYear(Year.of(2027), WEEKLY_3X1, Horizons.EVERYTHING), Year.of(2027));
            for (int day = 1; day <= 31; day++) {
                String mark = annual.get(LocalDate.of(2027, 1, day)).mark();
                String expected = switch (monthly.get(day)) {
                    case "On-site" -> "O";
                    case "Remote" -> "R";
                    default -> null;
                };
                assertEquals(expected, mark, "January " + day);
            }
        }

        @Test
        @DisplayName("The rendered cells carry the work-mode colors, and blank slots stay white")
        void renderedColors() throws IOException {
            Year year = Year.of(2027);
            CalendarExportRequest request = CalendarExportRequest.forYear(year, WEDNESDAY_EVERY_FOUR_WEEKS, Horizons.EVERYTHING);
            try (PDDocument document = Loader.loadPDF(render(request))) {
                BufferedImage page = renderPage(document);
                Map<LocalDate, AnnualDay> days = annualDays(document, year);
                for (Map.Entry<LocalDate, AnnualDay> entry : days.entrySet()) {
                    Word number = entry.getValue().number();
                    assertEquals(expectedColor(entry.getKey(), WEDNESDAY_EVERY_FOUR_WEEKS),
                            color(page, number.x() - 1.2f, number.baseline() + 2), entry.getKey().toString());
                }
                // January 2027 starts on a Friday: Sunday to Thursday of its first week are blank.
                Word januaryFirst = days.get(LocalDate.of(2027, 1, 1)).number();
                Word januarySecond = days.get(LocalDate.of(2027, 1, 2)).number();
                float pitch = januarySecond.x() - januaryFirst.x();
                for (int column = 1; column <= 5; column++) {
                    assertEquals(WHITE, color(page, januaryFirst.x() - column * pitch + pitch / 2,
                            januaryFirst.baseline() - 2), "blank slot " + column + " before January 1");
                }
            }
        }

        @Test
        @DisplayName("Readable compact sizes: numbers of 9.5 pt, marks, weekday and month names of 8 pt or more")
        void readableSizes() throws IOException {
            try (PDDocument document = Loader.loadPDF(render(CalendarExportRequest.forYear(Year.of(2027), WEEKLY_3X1, Horizons.EVERYTHING)))) {
                List<Word> words = PdfWords.of(document);
                assertAll(
                        () -> assertTrue(annualNumbers(words).stream().allMatch(word -> word.size() >= 9 && word.size() <= 10)),
                        () -> assertTrue(PdfWords.matching(words, word -> word.text().equals("R") || word.text().equals("O"))
                                .stream().allMatch(word -> word.size() >= 8)),
                        () -> assertTrue(PdfWords.matching(words, word -> SHORT_WEEKDAYS.contains(word.text()))
                                .stream().allMatch(word -> word.size() >= 8)),
                        () -> assertEquals(12 * 7, PdfWords.matching(words, word -> SHORT_WEEKDAYS.contains(word.text())).size()));
            }
        }
    }

    // ---- Reading documents ---------------------------------------------------------------

    static byte[] render(CalendarExportRequest request) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        new PdfCalendarExporter().writeTo(request, output);
        return output.toByteArray();
    }

    private static BufferedImage renderPage(PDDocument document) throws IOException {
        return new PDFRenderer(document).renderImage(0, RENDER_SCALE);
    }

    /** The color of the rendered page at a point given in PDF points from the top left. */
    private static int color(BufferedImage page, float x, float y) {
        return page.getRGB(Math.round(x * RENDER_SCALE), Math.round(y * RENDER_SCALE)) & 0xFFFFFF;
    }

    /** Day numbers of the monthly document: the bold 16 pt text. */
    private static List<Word> monthlyNumbers(List<Word> words) {
        return PdfWords.matching(words, word -> word.bold() && word.size() == 16 && word.text().matches("\\d{1,2}"));
    }

    private static boolean isModeLabel(String text) {
        return text.equals("Remote") || text.equals("On-site") || text.equals("Non-working day");
    }

    /** The label under each day number of a monthly document, by day of the month; empty without one. */
    private static Map<Integer, String> monthlyLabels(CalendarExportRequest request) throws IOException {
        try (PDDocument document = Loader.loadPDF(render(request))) {
            List<Word> words = PdfWords.of(document);
            List<Word> labels = PdfWords.matching(words, word -> word.size() == 10 && isModeLabel(word.text()));
            Map<Integer, String> result = new TreeMap<>();
            for (Word number : monthlyNumbers(words)) {
                String label = labels.stream()
                        .filter(candidate -> Math.abs(candidate.x() - number.x()) < 0.01f && candidate.baseline() > number.baseline()
                                && candidate.baseline() < number.baseline() + 45)
                        .min(Comparator.comparing(Word::baseline)).map(Word::text).orElse("");
                assertNull(result.put(Integer.parseInt(number.text()), label), "twice: " + number.text());
            }
            assertEquals(result.values().stream().filter(label -> !label.isEmpty()).count(), labels.size(), "none for blank slots");
            return result;
        }
    }

    private static List<Integer> daysLabeled(Map<Integer, String> labels, String label) {
        return labels.entrySet().stream().filter(entry -> entry.getValue().equals(label)).map(Map.Entry::getKey).toList();
    }

    /** The column, from 0 (Sunday) to 6, of a cell whose text starts at x. */
    private static int column(List<Word> headings, float x) {
        List<Word> sorted = headings.stream().sorted(Comparator.comparing(Word::centerX)).toList();
        float pitch = sorted.get(1).centerX() - sorted.get(0).centerX();
        for (int column = 0; column < sorted.size(); column++) {
            float center = sorted.get(column).centerX();
            if (x >= center - pitch / 2 && x < center + pitch / 2) {
                return column;
            }
        }
        return fail("No column at x = " + x);
    }

    /**
     * A date of the annual document: its number, its column within its month and its mark.
     *
     * @param mark R, O, or null for no mark
     */
    record AnnualDay(Word number, int column, String mark) {
    }

    private static List<Word> annualNumbers(List<Word> words) {
        return PdfWords.matching(words, word -> !word.bold() && word.size() == 9.5f && word.text().matches("\\d{1,2}"));
    }

    private static List<Word> monthHeadings(List<Word> words) {
        return PdfWords.matching(words, word -> word.bold() && word.size() == 11 && monthNames().contains(word.text()));
    }

    private static Map<LocalDate, AnnualDay> annualDays(CalendarExportRequest request, Year year) throws IOException {
        try (PDDocument document = Loader.loadPDF(render(request))) {
            return annualDays(document, year);
        }
    }

    /**
     * Finds the month of every day number from the month name above it, its weekday from the
     * weekday headings of that month, and its mark from the letter on its right.
     */
    private static Map<LocalDate, AnnualDay> annualDays(PDDocument document, Year year) throws IOException {
        List<Word> words = PdfWords.of(document);
        List<Word> headings = monthHeadings(words);
        List<Word> weekdays = PdfWords.matching(words, word -> word.bold() && SHORT_WEEKDAYS.contains(word.text()));
        List<Word> marks = PdfWords.matching(words, word -> word.bold() && word.size() == 8
                && (word.text().equals("R") || word.text().equals("O")));
        Map<LocalDate, AnnualDay> days = new HashMap<>();
        int assignedMarks = 0;
        for (Word number : annualNumbers(words)) {
            Word heading = headings.stream()
                    .filter(candidate -> candidate.x() <= number.x() && candidate.baseline() < number.baseline())
                    .max(Comparator.comparing(Word::baseline).thenComparing(Word::x))
                    .orElseThrow(() -> new AssertionError("No month above " + number));
            Month month = Month.valueOf(heading.text().toUpperCase(Locale.ROOT));
            List<Word> monthWeekdays = weekdays.stream()
                    .filter(day -> day.baseline() > heading.baseline() && day.baseline() < heading.baseline() + 20
                            && day.x() >= heading.x() - 1 && day.x() < heading.x() + 190)
                    .toList();
            assertEquals(7, monthWeekdays.size(), heading.text());
            int column = column(monthWeekdays, number.x());
            float pitch = monthWeekdays.get(1).centerX() - monthWeekdays.get(0).centerX();
            List<Word> numberMarks = marks.stream()
                    .filter(mark -> Math.abs(mark.baseline() - number.baseline()) < 3
                            && mark.x() > number.right() && mark.x() < number.x() + pitch - 2)
                    .toList();
            assertTrue(numberMarks.size() <= 1, () -> "Several marks for " + number);
            assignedMarks += numberMarks.size();
            LocalDate date = year.atMonth(month).atDay(Integer.parseInt(number.text()));
            AnnualDay previous = days.put(date, new AnnualDay(number, column,
                    numberMarks.isEmpty() ? null : numberMarks.getFirst().text()));
            assertNull(previous, () -> date + " appears twice");
        }
        // Every R and O belongs to a date, except the two of the legend, shown only with others.
        assertEquals(assignedMarks == 0 ? 0 : marks.size() - 2, assignedMarks, "no mark outside a dated cell");
        return days;
    }

    private static List<String> monthNames() {
        return Stream.of(Month.values()).map(month -> month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)).toList();
    }

    /** What a date must say, from the domain: weekends are never classified in print, and nothing is before the reference. */
    static String expectedLabel(LocalDate date, WorkSchedule schedule) {
        DayOfWeek day = date.getDayOfWeek();
        if (day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY) {
            return "Non-working day";
        }
        if (date.isBefore(schedule.getReferenceWeekStart())) {
            return "";
        }
        return schedule.getWorkMode(date) == WorkMode.ON_SITE ? "On-site" : "Remote";
    }

    private static int expectedColor(LocalDate date, WorkSchedule schedule) {
        return switch (expectedLabel(date, schedule)) {
            case "On-site" -> ON_SITE_COLOR;
            case "Remote" -> REMOTE_COLOR;
            case "" -> WHITE;
            default -> NON_WORKING_COLOR;
        };
    }
}
