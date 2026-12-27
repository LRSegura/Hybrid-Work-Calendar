package com.github.lrsegura.hybridworkcalendar.export;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.github.lrsegura.hybridworkcalendar.domain.CalendarOverlay;
import com.github.lrsegura.hybridworkcalendar.domain.CompanyDayOff;
import com.github.lrsegura.hybridworkcalendar.domain.Holiday;
import com.github.lrsegura.hybridworkcalendar.domain.HolidayCalendar;
import com.github.lrsegura.hybridworkcalendar.domain.Horizons;
import com.github.lrsegura.hybridworkcalendar.domain.VacationCalculator;
import com.github.lrsegura.hybridworkcalendar.domain.VacationRequest;
import com.github.lrsegura.hybridworkcalendar.domain.VacationResult;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.export.PdfWords.Word;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;

/**
 * VP-11 and VP-12: holidays and a vacation in both exports. The vacation of ten days from Monday
 * January 11, 2027 spends January 11 to 15, 18 to 20, 22 and 25, because the 21st is a holiday.
 */
class PlannerExportTest {

    private static final WorkSchedule WEEKLY_3X1 = new WorkSchedule(LocalDate.of(2027, 1, 17), 3, 1);
    private static final YearMonth JANUARY = YearMonth.of(2027, 1);
    private static final YearMonth FEBRUARY = YearMonth.of(2027, 2);
    /** A name that folds, needs escaping and cannot be written in the standard PDF fonts. */
    private static final String NAME = "Fiesta; ñandú, 春节 \\ " + "ж".repeat(40);
    private static final HolidayCalendar HOLIDAYS = HolidayCalendar.of(List.of(
            new Holiday(LocalDate.of(2027, 1, 21), NAME), new Holiday(LocalDate.of(2027, 1, 30), "")));
    private static final CalendarOverlay OVERLAY = new CalendarOverlay(HOLIDAYS, Optional.of((VacationResult)
            VacationCalculator.calculate(new VacationRequest(LocalDate.of(2027, 1, 11), 10), HOLIDAYS, WEEKLY_3X1, Horizons.EVERYTHING)));

    private static CalendarExportRequest period(ExportScope scope, YearMonth month, WorkSchedule schedule) {
        return CalendarExportRequest.of(scope, month, schedule, Horizons.EVERYTHING).withOverlay(OVERLAY, false);
    }

    private static List<Integer> days(ICalendarExportRequest request, ICalendarExportRequest.EventKind kind) {
        return request.getEvents().stream().filter(event -> event.kind() == kind)
                .map(event -> event.date().getDayOfMonth()).toList();
    }

    private static ICalendarExportRequest january(WorkSchedule schedule, EventCategory... categories) {
        return ICalendarExportRequest.of(period(ExportScope.MONTH, JANUARY, schedule), WorkdayFilter.ON_SITE_AND_REMOTE,
                Set.of(categories));
    }

    // ---- iCalendar -------------------------------------------------------------------------

    @Test
    @DisplayName("Schedule only: the same events as without holidays and vacation")
    void scheduleOnly() {
        for (WorkdayFilter filter : WorkdayFilter.values()) {
            assertEquals(ICalendarExportRequest.of(CalendarExportRequest.forMonth(JANUARY, WEEKLY_3X1, Horizons.EVERYTHING), filter).getEvents(),
                    ICalendarExportRequest.of(period(ExportScope.MONTH, JANUARY, WEEKLY_3X1), filter).getEvents());
        }
    }

    @Test
    @DisplayName("An included vacation day or holiday replaces the workday; one not included leaves it")
    void precedence() {
        // The cycle starts on the 17th; the vacation and the holidays do not depend on it.
        ICalendarExportRequest all = january(WEEKLY_3X1, EventCategory.values());
        ICalendarExportRequest withHolidays = january(WEEKLY_3X1, EventCategory.WORK_SCHEDULE, EventCategory.HOLIDAYS);
        ICalendarExportRequest vacationOnly = january(null, EventCategory.VACATION);
        assertAll(
                () -> assertEquals(List.of(11, 12, 13, 14, 15, 18, 19, 20, 22, 25),
                        days(all, ICalendarExportRequest.EventKind.VACATION)),
                () -> assertEquals(List.of(21, 30), days(all, ICalendarExportRequest.EventKind.HOLIDAY), "a Saturday too"),
                () -> assertEquals(List.of(), days(all, ICalendarExportRequest.EventKind.ON_SITE)),
                () -> assertEquals(List.of(26, 27, 28, 29), days(all, ICalendarExportRequest.EventKind.REMOTE)),
                () -> assertEquals(all.getEvents().size(),
                        all.getEvents().stream().map(ICalendarExportRequest.Event::date).distinct().count()),
                () -> assertEquals(List.of(18, 19, 20, 22), days(withHolidays, ICalendarExportRequest.EventKind.ON_SITE)),
                () -> assertEquals(10, vacationOnly.getEvents().size()));
    }

    @Test
    @DisplayName("Only the period's dates; without any event the exporter refuses the request")
    void clipping() {
        ICalendarExportRequest february = ICalendarExportRequest.of(period(ExportScope.MONTH, FEBRUARY, null),
                WorkdayFilter.ON_SITE_ONLY, EnumSet.of(EventCategory.VACATION, EventCategory.HOLIDAYS));
        assertAll(
                () -> assertEquals(List.of(), february.getEvents()),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new ICalendarExporter().writeTo(february, new ByteArrayOutputStream())));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"ENGLISH, Vacation, Public holiday", "SPANISH, Vacaciones, Día feriado"})
    @DisplayName("The file: summaries in the language, the user's name escaped and folded, transparent one-day events")
    void file(ApplicationLanguage language, String vacation, String holiday) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        new ICalendarExporter(Clock.fixed(Instant.parse("2027-01-02T03:04:05Z"), ZoneOffset.UTC)).writeTo(
                ICalendarExportRequest.of(period(ExportScope.YEAR, JANUARY, null).inLanguage(language),
                        WorkdayFilter.ON_SITE_ONLY, EnumSet.of(EventCategory.VACATION, EventCategory.HOLIDAYS)), output);
        List<Map<String, List<String>>> events = ICalendarReader.read(output.toByteArray()).events();
        String escaped = NAME.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,");
        assertAll(
                () -> assertEquals(12, events.size()),
                () -> assertEquals(vacation, ICalendarReader.value(events.getFirst(), "SUMMARY")),
                () -> assertEquals(holiday + ": " + escaped, ICalendarReader.value(events.get(8), "SUMMARY")),
                () -> assertEquals(holiday, ICalendarReader.value(events.getLast(), "SUMMARY")),
                () -> assertEquals("20270121", ICalendarReader.value(events.get(8), "DTSTART;VALUE=DATE")),
                () -> assertEquals("20270122", ICalendarReader.value(events.get(8), "DTEND;VALUE=DATE")),
                () -> assertTrue(events.stream().allMatch(event -> ICalendarReader.value(event, "TRANSP").equals("TRANSPARENT"))),
                () -> assertEquals(12, events.stream().map(event -> ICalendarReader.value(event, "UID")).distinct().count()));
    }

    // ---- Request ---------------------------------------------------------------------------

    @Test
    @DisplayName("Without a schedule there is something to export only where a holiday or the vacation is")
    void content() {
        CalendarOverlay holidaysOnly = new CalendarOverlay(HOLIDAYS, Optional.empty());
        assertAll(
                () -> assertTrue(period(ExportScope.MONTH, JANUARY, null).hasContent()),
                () -> assertFalse(period(ExportScope.MONTH, FEBRUARY, null).hasContent()),
                () -> assertTrue(period(ExportScope.YEAR, FEBRUARY, null).hasContent()),
                () -> assertTrue(CalendarExportRequest.of(ExportScope.MONTH, JANUARY, null, Horizons.EVERYTHING).withOverlay(holidaysOnly, true).hasContent()),
                () -> assertFalse(CalendarExportRequest.of(ExportScope.MONTH, JANUARY, null, Horizons.EVERYTHING).withOverlay(holidaysOnly, true).isSimulation()),
                () -> assertFalse(CalendarExportRequest.of(ExportScope.MONTH, JANUARY, null, Horizons.EVERYTHING).hasContent()),
                () -> assertTrue(period(ExportScope.MONTH, FEBRUARY, WEEKLY_3X1).hasContent()));
    }

    @Test
    @DisplayName("RF-18: a schedule that is not hybrid has no workdays to export and nothing by itself, only the planner's")
    void notHybrid() {
        for (WorkSchedule schedule : List.of(WorkSchedule.fullyOnSite(), WorkSchedule.fullyRemote())) {
            ICalendarExportRequest all = january(schedule, EventCategory.values());
            assertAll(
                    () -> assertEquals(january(null, EventCategory.values()).getEvents(), all.getEvents()),
                    () -> assertEquals(12, all.getEvents().size()),
                    () -> assertEquals(List.of(), january(schedule, EventCategory.WORK_SCHEDULE).getEvents()),
                    () -> assertTrue(period(ExportScope.MONTH, JANUARY, schedule).hasContent()),
                    () -> assertFalse(period(ExportScope.MONTH, FEBRUARY, schedule).hasContent()),
                    () -> assertFalse(CalendarExportRequest.forMonth(JANUARY, schedule, Horizons.EVERYTHING).hasContent()));
        }
    }

    // ---- PDF -------------------------------------------------------------------------------

    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({"ENGLISH, MONTH, Work mode: 100% on-site, Work mode: 100% remote",
            "ENGLISH, YEAR, Work mode: 100% on-site, Work mode: 100% remote",
            "SPANISH, MONTH, Modalidad: 100% presencial, Modalidad: 100% remoto",
            "SPANISH, YEAR, Modalidad: 100% presencial, Modalidad: 100% remoto"})
    @DisplayName("RF-18: the document names the work mode, without marks or legend of a cycle, and keeps the plan")
    void notHybridDocument(ApplicationLanguage language, ExportScope scope, String onSite, String remote) throws IOException {
        List<Word> none = words(period(scope, JANUARY, null).inLanguage(language));
        for (var expected : Map.of(WorkSchedule.fullyOnSite(), onSite, WorkSchedule.fullyRemote(), remote).entrySet()) {
            List<Word> words = words(period(scope, JANUARY, expected.getKey()).inLanguage(language));
            assertAll(
                    () -> assertEquals(1, count(words, expected.getValue())),
                    // Apart from that line, the document is the one without a schedule.
                    () -> assertEquals(none.size(), words.size()),
                    () -> assertEquals(1, none.stream().filter(word -> count(words, word.text()) == 0).count()));
        }
    }

    /** January 19 is a company day off, the 21st a holiday and one too, and the 23rd one on a Saturday. */
    private static final HolidayCalendar BOTH = HolidayCalendar.of(List.of(new Holiday(LocalDate.of(2027, 1, 21), "Eve"),
            new CompanyDayOff(LocalDate.of(2027, 1, 19), "Closing, site"), new CompanyDayOff(LocalDate.of(2027, 1, 21), "Bridge"),
            new CompanyDayOff(LocalDate.of(2027, 1, 23), "")));

    private static CalendarExportRequest withCompanyDays(ExportScope scope, WorkSchedule schedule) {
        return CalendarExportRequest.of(scope, JANUARY, schedule, Horizons.EVERYTHING).withOverlay(new CalendarOverlay(BOTH, Optional.of((VacationResult)
                VacationCalculator.calculate(new VacationRequest(LocalDate.of(2027, 1, 18), 2), BOTH, schedule, Horizons.EVERYTHING))), false);
    }

    @Test
    @DisplayName("RF-22 iCalendar: one event for a date, with both reasons if both are included; company days go before the workday")
    void companyDayEvents() throws IOException {
        ICalendarExportRequest all = ICalendarExportRequest.of(withCompanyDays(ExportScope.MONTH, WEEKLY_3X1),
                WorkdayFilter.ON_SITE_AND_REMOTE, Set.of(EventCategory.values()));
        ICalendarExportRequest companyOnly = ICalendarExportRequest.of(withCompanyDays(ExportScope.MONTH, WEEKLY_3X1),
                WorkdayFilter.ON_SITE_ONLY, Set.of(EventCategory.COMPANY_DAYS_OFF));
        ICalendarExportRequest workOnly = ICalendarExportRequest.of(withCompanyDays(ExportScope.MONTH, WEEKLY_3X1), WorkdayFilter.ON_SITE_ONLY);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        new ICalendarExporter().writeTo(all, output);
        Map<String, String> summaries = new java.util.HashMap<>();
        ICalendarReader.read(output.toByteArray()).events().forEach(event -> summaries.merge(
                ICalendarReader.value(event, "DTSTART;VALUE=DATE"), ICalendarReader.value(event, "SUMMARY"), (one, other) -> "twice"));
        assertAll(
                () -> assertEquals("Vacation", summaries.get("20270118")),
                () -> assertEquals("Company day off: Closing\\, site", summaries.get("20270119")),
                () -> assertEquals("Vacation", summaries.get("20270120")),
                () -> assertEquals("Public holiday: Eve / Company day off: Bridge", summaries.get("20270121")),
                () -> assertEquals("On-site Work", summaries.get("20270122")),
                () -> assertEquals("Company day off", summaries.get("20270123")),
                () -> assertEquals(List.of(19, 21, 23), days(companyOnly, ICalendarExportRequest.EventKind.COMPANY_DAY_OFF)),
                () -> assertEquals(3, companyOnly.getEvents().size()),
                () -> assertEquals(ICalendarExportRequest.of(CalendarExportRequest.forMonth(JANUARY, WEEKLY_3X1, Horizons.EVERYTHING),
                        WorkdayFilter.ON_SITE_ONLY).getEvents(), workOnly.getEvents(), "the schedule alone is as before"));
    }

    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({"ENGLISH, MONTH, Company day off", "ENGLISH, YEAR, Company day off",
            "SPANISH, MONTH, Día libre de empresa", "SPANISH, YEAR, Día libre de empresa"})
    @DisplayName("RF-22 PDF: legend and pink marks only with company days off in the period, no names, on one page")
    void companyDayDocument(ApplicationLanguage language, ExportScope scope, String legend) throws IOException {
        for (WorkSchedule schedule : java.util.Arrays.asList(WEEKLY_3X1, null, WorkSchedule.fullyRemote())) {
            CalendarExportRequest request = withCompanyDays(scope, schedule).inLanguage(language);
            List<Word> words = words(request);
            List<Word> without = words(period(scope, JANUARY, schedule).inLanguage(language));
            assertAll(
                    () -> assertEquals(1, count(words, legend)),
                    () -> assertEquals(0, count(without, legend)),
                    () -> assertTrue(words.stream().noneMatch(word -> word.text().contains("Closing") || word.text().contains("Bridge"))));
            try (PDDocument with = Loader.loadPDF(PdfCalendarExporterTest.render(request))) {
                var image = new PDFRenderer(with).renderImage(0, 3);
                assertTrue(pixels(image, 0xBE185D) > 20 && pixels(image, 0x0F766E) > 20, "both reasons are marked");
            }
        }
    }

    private static List<Word> words(CalendarExportRequest request) throws IOException {
        try (PDDocument document = Loader.loadPDF(PdfCalendarExporterTest.render(request))) {
            assertEquals(1, document.getNumberOfPages());
            List<Word> words = PdfWords.of(document);
            float width = document.getPage(0).getMediaBox().getWidth();
            words.forEach(word -> assertTrue(word.x() >= 28 && word.right() <= width - 28, word::toString));
            return words;
        }
    }

    private static long count(List<Word> words, String text) {
        return words.stream().filter(word -> word.text().equals(text)).count();
    }

    @Test
    @DisplayName("Month: words for vacation days and holidays, the modes kept, the legend and the whole plan")
    void month() throws IOException {
        List<Word> words = words(period(ExportScope.MONTH, JANUARY, WEEKLY_3X1));
        List<Word> plain = words(CalendarExportRequest.forMonth(JANUARY, WEEKLY_3X1, Horizons.EVERYTHING));
        assertAll(
                () -> assertEquals(10, count(words, "Vacation")),
                () -> assertEquals(2, count(words, "Holiday")),
                () -> assertEquals(count(plain, "On-site"), count(words, "On-site")),
                () -> assertEquals(count(plain, "Remote"), count(words, "Remote")),
                () -> assertEquals(1, count(words, "Vacation day")),
                () -> assertEquals(1, count(words, "Day off")),
                () -> assertEquals(1, count(words, "Public holiday")),
                () -> assertEquals(1, count(words, "Whole vacation plan: 2027-01-11 to 2027-01-25, back to work on "
                        + "2027-01-26; 10 vacation days used")),
                () -> assertEquals(0, count(plain, "Vacation day")));
    }

    @ParameterizedTest(name = "{0} {1} schedule: {2}")
    @CsvSource({"ENGLISH, MONTH, true", "ENGLISH, YEAR, false", "SPANISH, MONTH, false", "SPANISH, YEAR, true"})
    @DisplayName("Every combination fits one page; a simulation says so; a period without the vacation says nothing of it")
    void combinations(ApplicationLanguage language, ExportScope scope, boolean scheduled) throws IOException {
        WorkSchedule schedule = scheduled ? WEEKLY_3X1 : null;
        CalendarExportRequest request = CalendarExportRequest.of(scope, JANUARY, schedule, Horizons.EVERYTHING).withOverlay(OVERLAY, true)
                .inLanguage(language);
        List<Word> words = words(request);
        String simulation = language == ApplicationLanguage.ENGLISH ? "Unsaved vacation simulation" : "Simulación sin guardar";
        String none = language == ApplicationLanguage.ENGLISH ? "No active work cycle" : "Sin ciclo de trabajo activo";
        assertAll(
                () -> assertTrue(words.stream().anyMatch(word -> word.text().startsWith(simulation))),
                () -> assertEquals(scheduled ? 0 : 1, count(words, none)),
                () -> assertEquals(scheduled, words.stream().anyMatch(word -> word.text().startsWith("Remot"))));
        CalendarExportRequest february = CalendarExportRequest.of(ExportScope.MONTH, FEBRUARY, WEEKLY_3X1, Horizons.EVERYTHING)
                .withOverlay(OVERLAY, true).inLanguage(language);
        assertTrue(words(february).stream().noneMatch(word -> word.text().startsWith(simulation)));
    }

    @Test
    @DisplayName("The marks: filled violet for a vacation day, hollow for a day off, teal for a holiday, over the mode's color")
    void marks() throws IOException {
        for (ExportScope scope : ExportScope.values()) {
            try (PDDocument with = Loader.loadPDF(PdfCalendarExporterTest.render(period(scope, JANUARY, WEEKLY_3X1)));
                    PDDocument without = Loader.loadPDF(PdfCalendarExporterTest.render(
                            CalendarExportRequest.of(scope, JANUARY, WEEKLY_3X1, Horizons.EVERYTHING)))) {
                var marked = new PDFRenderer(with).renderImage(0, 3);
                var plain = new PDFRenderer(without).renderImage(0, 3);
                assertAll(
                        () -> assertTrue(pixels(marked, 0x7C3AED) > 100, "vacation, " + scope),
                        () -> assertTrue(pixels(marked, 0x0F766E) > 20, "holidays, " + scope),
                        () -> assertEquals(0, pixels(plain, 0x7C3AED) + pixels(plain, 0x0F766E)));
            }
        }
    }

    private static long pixels(java.awt.image.BufferedImage image, int color) {
        long count = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if ((image.getRGB(x, y) & 0xFFFFFF) == color) {
                    count++;
                }
            }
        }
        return count;
    }
}
