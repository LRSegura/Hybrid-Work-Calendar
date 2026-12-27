package com.github.lrsegura.hybridworkcalendar.export;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Month;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.encoding.WinAnsiEncoding;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import com.github.lrsegura.hybridworkcalendar.domain.Horizons;
import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.export.PdfWords.Word;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedReason;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * The exports in Spanish (RF-16): the PDF document's texts and marks, and the iCalendar event
 * summaries. Everything else, the dates, the file names and the file format, is the same in both
 * languages. The English documents are checked by {@link PdfCalendarExporterTest} and
 * {@link ICalendarExporterTest}.
 */
class LocalizedExportTest {

    private static final float A4_LONG_SIDE = 841.89f;
    private static final float A4_SHORT_SIDE = 595.28f;
    private static final float MARGIN = 28.35f;
    private static final float HELVETICA_CAP_HEIGHT = 0.718f;

    private static final WorkSchedule WEEKLY_3X1 = new WorkSchedule(LocalDate.of(2027, 1, 3), 3, 1);
    private static final WorkSchedule WEDNESDAY_EVERY_FOUR_WEEKS =
            WorkSchedule.singleDayEveryFourWeeks(LocalDate.of(2026, 11, 29), DayOfWeek.WEDNESDAY);
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-23T22:00:00Z"), ZoneId.of("Europe/Madrid"));

    @TempDir
    java.nio.file.Path temporaryDirectory;

    private static CalendarExportRequest spanish(CalendarExportRequest request) {
        return request.inLanguage(ApplicationLanguage.SPANISH);
    }

    private static byte[] render(CalendarExportRequest request) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        new PdfCalendarExporter().writeTo(request, output);
        return output.toByteArray();
    }

    private static String text(PDDocument document) throws IOException {
        return new PDFTextStripper().getText(document);
    }

    @Nested
    @DisplayName("PDF document")
    class Pdf {

        @Test
        @DisplayName("A Spanish month: one A4 landscape page, Spanish title, schedule, headings, labels and legend")
        void spanishMonth() throws IOException {
            try (PDDocument document = Loader.loadPDF(render(spanish(CalendarExportRequest.forMonth(
                    YearMonth.of(2027, 1), WEEKLY_3X1, Horizons.EVERYTHING))))) {
                PDPage page = document.getPage(0);
                String text = text(document);
                assertAll(
                        () -> assertEquals(1, document.getNumberOfPages()),
                        () -> assertEquals(PDRectangle.A4.getHeight(), page.getMediaBox().getWidth(), 0.01f),
                        () -> assertEquals("Hybrid Work Calendar - Enero de 2027",
                                document.getDocumentInformation().getTitle()),
                        () -> assertEquals("Hybrid Work Calendar", document.getDocumentInformation().getCreator()),
                        () -> assertEquals(Set.of(COSName.TITLE, COSName.CREATOR),
                                document.getDocumentInformation().getCOSObject().keySet()),
                        () -> assertTrue(text.contains("Enero de 2027"), text),
                        () -> assertTrue(text.contains("Ciclo semanal: 3 semanas remotas + 1 semana presencial, que se repite"),
                                text),
                        () -> assertTrue(text.contains("Referencia: semana que empieza el domingo 2027-01-03, "
                                + "la primera semana presencial del ciclo"), text),
                        () -> assertTrue(text.contains("Domingo") && text.contains("Miércoles") && text.contains("Sábado"),
                                text),
                        () -> assertTrue(text.contains("Día no laborable (sábado y domingo)"), text),
                        () -> assertFalse(text.contains("Remote") || text.contains("On-site") || text.contains("Weekly"),
                                "no English text is left: " + text));
            }
        }

        @Test
        @DisplayName("A Spanish single-day schedule describes its weekday and reference in Spanish")
        void spanishSingleDay() throws IOException {
            try (PDDocument document = Loader.loadPDF(render(spanish(CalendarExportRequest.forMonth(
                    YearMonth.of(2026, 12), WEDNESDAY_EVERY_FOUR_WEEKS, Horizons.EVERYTHING))))) {
                String text = text(document);
                assertAll(
                        () -> assertTrue(text.contains("Un día presencial cada 4 semanas: miércoles; "
                                + "los demás días laborables son remotos"), text),
                        () -> assertTrue(text.contains("Referencia: presencial el miércoles 2026-12-02 "
                                + "(semana que empieza el domingo 2026-11-29), y luego cada 28 días"), text));
            }
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(ApplicationLanguage.class)
        @DisplayName("The monthly labels follow WorkSchedule in each language")
        void monthlyLabels(ApplicationLanguage language) throws IOException {
            Messages messages = Messages.of(language);
            YearMonth month = YearMonth.of(2027, 2);
            for (WorkSchedule schedule : List.of(WEEKLY_3X1, WEDNESDAY_EVERY_FOUR_WEEKS)) {
                try (PDDocument document = Loader.loadPDF(render(
                        CalendarExportRequest.forMonth(month, schedule, Horizons.EVERYTHING).inLanguage(language)))) {
                    List<Word> words = calendarWords(document, messages);
                    for (WorkMode mode : WorkMode.values()) {
                        String label = messages.text("pdf.label." + mode.name());
                        long expected = workdays(month.atDay(1), month.atEndOfMonth().plusDays(1)).stream()
                                .filter(date -> schedule.getWorkMode(date) == mode).count();
                        assertEquals(expected, PdfWords.matching(words, word -> word.text().equals(label)).size(),
                                () -> language + " " + schedule + " " + label);
                    }
                }
            }
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(ApplicationLanguage.class)
        @DisplayName("The annual marks follow WorkSchedule: R and O in English, R and P in Spanish")
        void annualMarks(ApplicationLanguage language) throws IOException {
            String onSiteMark = language == ApplicationLanguage.ENGLISH ? "O" : "P";
            String otherMark = language == ApplicationLanguage.ENGLISH ? "P" : "O";
            Year year = Year.of(2027);
            for (WorkSchedule schedule : List.of(WEEKLY_3X1, WEDNESDAY_EVERY_FOUR_WEEKS)) {
                List<LocalDate> workdays = workdays(Horizons.later(year.atDay(1), schedule.getReferenceWeekStart()),
                        year.plusYears(1).atDay(1));
                try (PDDocument document = Loader.loadPDF(render(
                        CalendarExportRequest.forYear(year, schedule, Horizons.EVERYTHING).inLanguage(language)))) {
                    List<Word> words = calendarWords(document, Messages.of(language));
                    long onSite = workdays.stream().filter(date -> schedule.getWorkMode(date) == WorkMode.ON_SITE).count();
                    long remote = workdays.size() - onSite;
                    String legend = text(document);
                    assertAll(
                            () -> assertEquals(onSite, PdfWords.matching(words, word -> word.text().equals(onSiteMark)).size()),
                            () -> assertEquals(remote, PdfWords.matching(words, word -> word.text().equals("R")).size()),
                            () -> assertTrue(PdfWords.matching(words, word -> word.text().equals(otherMark)).isEmpty()),
                            () -> assertTrue(legend.contains(Messages.of(language).text("pdf.label.ON_SITE")
                                    + " (" + onSiteMark + ")"), legend));
                }
            }
        }

        @ParameterizedTest(name = "{0} {2}")
        @MethodSource("com.github.lrsegura.hybridworkcalendar.export.PdfCalendarExporterTest#schedulesAndYears")
        @DisplayName("Spanish text, the longest included, stays within the margins and overlaps nothing")
        void spanishLayout(String name, WorkSchedule schedule, Year year) throws IOException {
            for (CalendarExportRequest request : List.of(spanish(CalendarExportRequest.forYear(year, schedule, Horizons.EVERYTHING)),
                    spanish(CalendarExportRequest.forMonth(year.atMonth(Month.SEPTEMBER), schedule, Horizons.EVERYTHING)))) {
                try (PDDocument document = Loader.loadPDF(render(request))) {
                    assertEquals(1, document.getNumberOfPages());
                    List<Word> words = PdfWords.of(document);
                    for (Word word : words) {
                        assertTrue(word.x() >= MARGIN - 0.01f && word.right() <= A4_LONG_SIDE - MARGIN + 0.01f
                                && word.baseline() - HELVETICA_CAP_HEIGHT * word.size() >= MARGIN - 0.01f
                                && word.baseline() <= A4_SHORT_SIDE - MARGIN + 0.01f, () -> request + ": " + word);
                    }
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
        @DisplayName("Accents are drawn with the standard Helvetica fonts in WinAnsi encoding and read back as written")
        void accentsInWinAnsi() throws IOException {
            try (PDDocument document = Loader.loadPDF(render(spanish(CalendarExportRequest.forYear(
                    Year.of(2026), WEDNESDAY_EVERY_FOUR_WEEKS, Horizons.EVERYTHING))))) {
                PDPage page = document.getPage(0);
                List<PDFont> fonts = new ArrayList<>();
                for (COSName name : page.getResources().getFontNames()) {
                    fonts.add(page.getResources().getFont(name));
                }
                String text = text(document);
                assertAll(
                        () -> assertEquals(Set.of("Helvetica", "Helvetica-Bold"),
                                fonts.stream().map(PDFont::getName).collect(Collectors.toSet())),
                        () -> assertTrue(fonts.stream().allMatch(font -> font instanceof PDType1Font type1
                                && type1.isStandard14() && type1.getEncoding() instanceof WinAnsiEncoding)),
                        () -> assertTrue(text.contains("Sábado") || text.contains("sábado"), text),
                        () -> assertTrue(text.contains("miércoles"), text),
                        () -> assertTrue(text.contains("Día no laborable"), text),
                        () -> assertTrue(text.contains("Septiembre"), text));
            }
        }

        @Test
        @DisplayName("The suggested file name is in the language of the export; its period and the schedule do not depend on it")
        void fileNames() {
            for (CalendarExportRequest request : List.of(CalendarExportRequest.forMonth(YearMonth.of(2027, 1), WEEKLY_3X1, Horizons.EVERYTHING),
                    CalendarExportRequest.forYear(Year.of(2027), WEEKLY_3X1, Horizons.EVERYTHING))) {
                CalendarExportRequest inSpanish = spanish(request);
                assertAll(
                        () -> assertTrue(request.getDefaultFileName().startsWith("work-calendar-2027")),
                        () -> assertEquals(request.getDefaultFileName().replace("work-calendar-", "calendario-laboral-"),
                                inSpanish.getDefaultFileName()),
                        () -> assertEquals(request.getDefaultFileName(ICalendarExportRequest.EXTENSION)
                                .replace("work-calendar-", "calendario-laboral-"),
                                inSpanish.getDefaultFileName(ICalendarExportRequest.EXTENSION)),
                        () -> assertEquals(request.getSchedule(), inSpanish.getSchedule()),
                        () -> assertNotEquals(request, inSpanish, "the language is part of the request"));
            }
        }
    }

    @Nested
    @DisplayName("iCalendar file")
    class ICalendar {

        private final ICalendarExporter exporter = new ICalendarExporter(CLOCK);

        private ICalendarReader export(ICalendarExportRequest request) throws IOException {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            exporter.writeTo(request, output);
            return ICalendarReader.read(output.toByteArray());
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(WorkdayFilter.class)
        @DisplayName("Spanish summaries, with the same events, dates and properties as in English")
        void spanishSummaries(WorkdayFilter filter) throws IOException {
            for (WorkSchedule schedule : List.of(WEEKLY_3X1, WEDNESDAY_EVERY_FOUR_WEEKS)) {
                for (CalendarExportRequest period : List.of(CalendarExportRequest.forMonth(YearMonth.of(2027, 1), schedule, Horizons.EVERYTHING),
                        CalendarExportRequest.forYear(Year.of(2027), schedule, Horizons.EVERYTHING))) {
                    ICalendarReader english = export(ICalendarExportRequest.of(period, filter));
                    ICalendarReader spanish = export(ICalendarExportRequest.of(spanish(period), filter));
                    assertEquals(english.startDates(), spanish.startDates());
                    for (int index = 0; index < english.events().size(); index++) {
                        Map<String, List<String>> inEnglish = english.events().get(index);
                        Map<String, List<String>> inSpanish = spanish.events().get(index);
                        String expected = switch (ICalendarReader.value(inEnglish, "SUMMARY")) {
                            case "On-site Work" -> "Trabajo presencial";
                            case "Remote Work" -> "Trabajo remoto";
                            default -> throw new AssertionError(inEnglish);
                        };
                        assertAll(
                                () -> assertEquals(expected, ICalendarReader.value(inSpanish, "SUMMARY")),
                                () -> assertEquals(inEnglish.keySet(), inSpanish.keySet()),
                                () -> assertEquals(ICalendarReader.value(inEnglish, "DTSTART;VALUE=DATE"),
                                        ICalendarReader.value(inSpanish, "DTSTART;VALUE=DATE")),
                                () -> assertEquals(ICalendarReader.value(inEnglish, "DTEND;VALUE=DATE"),
                                        ICalendarReader.value(inSpanish, "DTEND;VALUE=DATE")),
                                () -> assertEquals(ICalendarReader.value(inEnglish, "DTSTAMP"),
                                        ICalendarReader.value(inSpanish, "DTSTAMP")),
                                () -> assertEquals("TRANSPARENT", ICalendarReader.value(inSpanish, "TRANSP")),
                                () -> assertNotEquals(ICalendarReader.value(inEnglish, "UID"),
                                        ICalendarReader.value(inSpanish, "UID")));
                    }
                    assertTrue(spanish.lines().contains("PRODID:-//Hybrid Work Calendar//EN"), "the producer is unchanged");
                }
            }
        }

        @Test
        @DisplayName("A Spanish request without workdays is refused, and an unsupported year is explained in Spanish")
        void spanishRefusals() {
            CalendarExportRequest outside = spanish(CalendarExportRequest.forYear(Year.of(10000), WEEKLY_3X1, Horizons.EVERYTHING));
            IllegalArgumentException unsupported = assertThrows(IllegalArgumentException.class,
                    () -> ICalendarExportRequest.of(outside, WorkdayFilter.ON_SITE_ONLY));
            LocalizedReason reason = assertInstanceOf(LocalizedReason.class, unsupported);
            assertAll(
                    () -> assertTrue(Messages.of(ApplicationLanguage.SPANISH).render(reason.localizedReason())
                            .startsWith("+10000 "), () -> Messages.of(ApplicationLanguage.SPANISH)
                            .render(reason.localizedReason())),
                    () -> assertTrue(unsupported.getMessage().contains("cannot be exported to iCalendar"),
                            "the exception message stays in English"));
        }
    }

    /** The words of the page above its legend, which repeats each label or mark once. */
    private static List<Word> calendarWords(PDDocument document, Messages messages) throws IOException {
        List<Word> words = PdfWords.of(document);
        String nonWorking = messages.text("pdf.legend.nonWorking");
        float legend = words.stream().filter(word -> word.text().equals(nonWorking)).findFirst()
                .orElseThrow(() -> new AssertionError("no legend: " + words)).baseline();
        return PdfWords.matching(words, word -> word.baseline() < legend - 1);
    }

    /** Monday to Friday from a date to an exclusive end, by plain day arithmetic. */
    private static List<LocalDate> workdays(LocalDate from, LocalDate end) {
        TreeSet<LocalDate> days = new TreeSet<>();
        for (LocalDate date = from; date.isBefore(end); date = date.plusDays(1)) {
            if (date.getDayOfWeek() != DayOfWeek.SATURDAY && date.getDayOfWeek() != DayOfWeek.SUNDAY) {
                days.add(date);
            }
        }
        return List.copyOf(days);
    }
}
