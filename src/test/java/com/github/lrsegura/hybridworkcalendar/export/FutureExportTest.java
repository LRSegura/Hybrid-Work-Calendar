package com.github.lrsegura.hybridworkcalendar.export;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import com.github.lrsegura.hybridworkcalendar.domain.CalendarOverlay;
import com.github.lrsegura.hybridworkcalendar.domain.CompanyDayOff;
import com.github.lrsegura.hybridworkcalendar.domain.Holiday;
import com.github.lrsegura.hybridworkcalendar.domain.HolidayCalendar;
import com.github.lrsegura.hybridworkcalendar.domain.Horizons;
import com.github.lrsegura.hybridworkcalendar.domain.PlanningHorizon;
import com.github.lrsegura.hybridworkcalendar.domain.VacationCalculator;
import com.github.lrsegura.hybridworkcalendar.domain.VacationRequest;
import com.github.lrsegura.hybridworkcalendar.domain.VacationResult;
import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.export.ICalendarExportRequest.EventKind;
import com.github.lrsegura.hybridworkcalendar.export.PdfWords.Word;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;

/**
 * F12 to F14 (RF-25): both exports hold nothing before the day they were asked for, and no work
 * before the cycle starts. As of Tuesday, June 15, 2027 unless a test says otherwise.
 */
class FutureExportTest {

    private static final PlanningHorizon JUNE_15 = Horizons.asOf("2027-06-15");
    private static final YearMonth JUNE = YearMonth.of(2027, 6);
    /** On-site from July 5 to 9, then three remote weeks. */
    private static final WorkSchedule JULY_4 = new WorkSchedule(LocalDate.of(2027, 7, 4), 3, 1);
    /** The same weeks on-site and remote, from May 9. */
    private static final WorkSchedule MAY_9 = new WorkSchedule(LocalDate.of(2027, 5, 9), 3, 1);
    private static final HolidayCalendar DAYS = HolidayCalendar.of(List.of(
            new Holiday(june(10), "Over"), new Holiday(june(24), "Sample"), new CompanyDayOff(june(25), ""),
            new Holiday(june(26), "Saturday")));

    private static LocalDate june(int day) {
        return LocalDate.of(2027, 6, day);
    }

    private static CalendarOverlay overlay(HolidayCalendar days, LocalDate start, int count) {
        return new CalendarOverlay(days, Optional.of((VacationResult) VacationCalculator.calculate(
                new VacationRequest(start, count), days, null, JUNE_15)));
    }

    private static List<LocalDate> dates(ICalendarExportRequest request, EventKind kind) {
        return request.getEvents().stream().filter(event -> event.kind() == kind).map(ICalendarExportRequest.Event::date).toList();
    }

    private static List<Word> words(CalendarExportRequest request) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        new PdfCalendarExporter().writeTo(request, output);
        try (PDDocument document = Loader.loadPDF(output.toByteArray())) {
            assertEquals(1, document.getNumberOfPages());
            float width = document.getPage(0).getMediaBox().getWidth();
            List<Word> words = PdfWords.of(document);
            words.forEach(word -> assertTrue(word.x() >= 0 && word.right() <= width, word.text()));
            return words;
        }
    }

    private static long count(List<Word> words, String text) {
        return words.stream().filter(word -> word.text().equals(text)).count();
    }

    private static boolean has(List<Word> words, String text) {
        return words.stream().anyMatch(word -> word.text().contains(text));
    }

    // ---- F12 -------------------------------------------------------------------------------

    @Test
    @DisplayName("F12 a period that is over is refused, whoever asks; the current ones are not")
    void periods() {
        assertAll(
                () -> assertThrows(IllegalArgumentException.class,
                        () -> CalendarExportRequest.forMonth(JUNE.minusMonths(1), MAY_9, JUNE_15)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> CalendarExportRequest.forYear(Year.of(2026), MAY_9, JUNE_15)),
                () -> assertTrue(CalendarExportRequest.forMonth(JUNE, MAY_9, JUNE_15).hasContent()),
                () -> assertTrue(CalendarExportRequest.forYear(Year.of(2027), MAY_9, JUNE_15).hasContent()));
    }

    @Test
    @DisplayName("F12 only what is left counts as content, and the day is part of the request")
    void content() {
        CalendarExportRequest june = CalendarExportRequest.forMonth(JUNE, JULY_4, JUNE_15);
        CalendarOverlay past = new CalendarOverlay(HolidayCalendar.of(List.of(new Holiday(june(10), ""))), Optional.empty());
        CalendarOverlay left = new CalendarOverlay(HolidayCalendar.of(List.of(new Holiday(june(15), ""))), Optional.empty());
        assertAll(
                () -> assertFalse(june.hasContent(), "the cycle starts in July"),
                () -> assertTrue(CalendarExportRequest.forYear(Year.of(2027), JULY_4, JUNE_15).hasContent()),
                () -> assertFalse(june.withOverlay(past, false).hasContent()),
                () -> assertTrue(june.withOverlay(left, false).hasContent()),
                () -> assertTrue(june.withOverlay(overlay(DAYS, june(7), 10), false).hasContent()),
                () -> assertEquals(june, CalendarExportRequest.forMonth(JUNE, JULY_4, Horizons.asOf("2027-06-15"))),
                () -> assertNotEquals(june, CalendarExportRequest.forMonth(JUNE, JULY_4, Horizons.asOf("2027-06-16"))),
                () -> assertEquals(JUNE_15, june.withOverlay(left, true).inLanguage(ApplicationLanguage.SPANISH)
                        .startedFrom(ExportOrigin.VACATION_PLANNER).getHorizon()));
    }

    // ---- F14 -------------------------------------------------------------------------------

    @Test
    @DisplayName("F14 the current month has work from today on, of the phase the cycle had, and a later cycle none")
    void workdays() {
        // From May 9: on-site from June 6 to 12, then remote until July 3.
        ICalendarExportRequest current = ICalendarExportRequest.of(CalendarExportRequest.forMonth(JUNE, MAY_9, JUNE_15),
                WorkdayFilter.ON_SITE_AND_REMOTE);
        assertAll(
                () -> assertEquals(List.of(), dates(current, EventKind.ON_SITE)),
                () -> assertEquals(Stream.of(15, 16, 17, 18, 21, 22, 23, 24, 25, 28, 29, 30).map(FutureExportTest::june).toList(),
                        dates(current, EventKind.REMOTE)),
                () -> assertEquals(List.of(), ICalendarExportRequest.of(CalendarExportRequest.forMonth(JUNE, JULY_4, JUNE_15),
                        WorkdayFilter.ON_SITE_AND_REMOTE).getEvents()));
    }

    static Stream<WorkSchedule> schedules() {
        return Stream.of(MAY_9, JULY_4, new WorkSchedule(LocalDate.of(2025, 1, 5), 2, 2),
                WorkSchedule.singleDayEveryFourWeeks(LocalDate.of(2027, 6, 13), DayOfWeek.WEDNESDAY));
    }

    @ParameterizedTest
    @MethodSource("schedules")
    @DisplayName("F14 the months left add up to their year, without a past, repeated or unassigned date")
    void monthsAndYear(WorkSchedule schedule) {
        CalendarOverlay overlay = overlay(DAYS, june(7), 14);
        List<ICalendarExportRequest.Event> months = new ArrayList<>();
        for (YearMonth month = JUNE; month.getYear() == 2027; month = month.plusMonths(1)) {
            months.addAll(ICalendarExportRequest.of(CalendarExportRequest.forMonth(month, schedule, JUNE_15).withOverlay(overlay, false),
                    WorkdayFilter.ON_SITE_AND_REMOTE, EnumSet.allOf(EventCategory.class)).getEvents());
        }
        List<ICalendarExportRequest.Event> year = ICalendarExportRequest.of(
                CalendarExportRequest.forYear(Year.of(2027), schedule, JUNE_15).withOverlay(overlay, false),
                WorkdayFilter.ON_SITE_AND_REMOTE, EnumSet.allOf(EventCategory.class)).getEvents();
        assertAll(
                () -> assertEquals(year, months),
                () -> assertEquals(year.size(), year.stream().map(ICalendarExportRequest.Event::date).distinct().count()),
                () -> assertTrue(year.stream().noneMatch(event -> event.date().isBefore(june(15)))));
        for (ICalendarExportRequest.Event event : year) {
            WorkMode expected = Horizons.expectedMode(event.date(), schedule, june(15));
            switch (event.kind()) {
                case ON_SITE -> assertEquals(WorkMode.ON_SITE, expected, event::toString);
                case REMOTE -> assertEquals(WorkMode.REMOTE, expected, event::toString);
                default -> { }
            }
        }
    }

    @Test
    @DisplayName("F14 a vacation that goes on and the registered days are included from today on, before the cycle too")
    void overlays() throws IOException {
        // Fourteen days from June 7 without the 10th, 24th and 25th: the last one is the 29th.
        CalendarExportRequest period = CalendarExportRequest.forMonth(JUNE, JULY_4, JUNE_15)
                .withOverlay(overlay(DAYS, june(7), 14), false);
        ICalendarExportRequest all = ICalendarExportRequest.of(period, WorkdayFilter.ON_SITE_AND_REMOTE,
                EnumSet.allOf(EventCategory.class));
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        new ICalendarExporter().writeTo(all, output);
        List<LocalDate> written = ICalendarReader.read(output.toByteArray()).startDates();
        assertAll(
                () -> assertEquals(Stream.of(15, 16, 17, 18, 21, 22, 23, 28, 29).map(FutureExportTest::june).toList(),
                        dates(all, EventKind.VACATION)),
                () -> assertEquals(List.of(june(24), june(26)), dates(all, EventKind.HOLIDAY), "a Saturday too"),
                () -> assertEquals(12, all.getEvents().size()),
                () -> assertEquals(all.getEvents().stream().map(ICalendarExportRequest.Event::date).toList(), written),
                () -> assertThrows(IllegalArgumentException.class, () -> new ICalendarExporter().writeTo(ICalendarExportRequest.of(
                        period, WorkdayFilter.ON_SITE_AND_REMOTE, Set.of(EventCategory.WORK_SCHEDULE)), new ByteArrayOutputStream())));
    }

    // ---- F13 -------------------------------------------------------------------------------

    @ParameterizedTest(name = "{0}")
    @EnumSource(ApplicationLanguage.class)
    @DisplayName("F13 the current month keeps its dates and labels only the workdays left")
    void month(ApplicationLanguage language) throws IOException {
        List<Word> words = words(CalendarExportRequest.forMonth(JUNE, MAY_9, JUNE_15).inLanguage(language));
        boolean spanish = language == ApplicationLanguage.SPANISH;
        String remote = spanish ? "Remoto" : "Remote";
        // June 15 to 18, 21 to 25 and 28 to 30.
        long labels = words.stream().filter(word -> word.text().equals(remote)).count();
        assertAll(
                () -> assertEquals(12 + 1, labels, "with the legend"),
                () -> assertTrue(has(words, spanish ? "Fecha pasada" : "Past date")),
                () -> assertFalse(has(words, spanish ? "Antes del ciclo laboral" : "Before the work cycle")),
                () -> assertTrue(Stream.of("8", "14", "15", "30").allMatch(day -> count(words, day) >= 1)));
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(ApplicationLanguage.class)
    @DisplayName("F13 before the cycle a month with a holiday says that it has no workdays and labels none")
    void beforeTheCycle(ApplicationLanguage language) throws IOException {
        boolean spanish = language == ApplicationLanguage.SPANISH;
        List<Word> words = words(CalendarExportRequest.forMonth(JUNE, JULY_4, JUNE_15)
                .withOverlay(overlay(DAYS, june(7), 14), false).inLanguage(language));
        assertAll(
                () -> assertTrue(has(words, spanish ? "Este período no tiene días laborables actuales o futuros del ciclo"
                        : "This period has no current or future workdays of the cycle")),
                () -> assertTrue(has(words, spanish ? "Antes del ciclo laboral" : "Before the work cycle")),
                () -> assertTrue(has(words, spanish ? "Fecha pasada" : "Past date")),
                () -> assertEquals(0, count(words, spanish ? "Remoto" : "Remote")),
                () -> assertEquals(0, count(words, spanish ? "Presencial" : "On-site")),
                () -> assertTrue(has(words, "2027-06-07"), "the vacation keeps its own dates"));
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(ApplicationLanguage.class)
    @DisplayName("F13 the year keeps its twelve months and marks only the workdays from the cycle on")
    void year(ApplicationLanguage language) throws IOException {
        boolean spanish = language == ApplicationLanguage.SPANISH;
        CalendarExportRequest request = CalendarExportRequest.forYear(Year.of(2027), JULY_4, JUNE_15)
                .withOverlay(overlay(DAYS, june(7), 14), false).inLanguage(language);
        List<Word> words = words(request);
        long onSite = Stream.iterate(june(1), date -> date.getYear() == 2027, date -> date.plusDays(1))
                .filter(date -> Horizons.expectedMode(date, JULY_4, june(15)) == WorkMode.ON_SITE).count();
        assertAll(
                // On-site weeks from July 5, August 2 and 30, September 27, October 25, November 22 and December 20.
                () -> assertEquals(35, onSite),
                () -> assertEquals(35 + 1, count(words, spanish ? "P" : "O"), "with the legend"),
                () -> assertTrue(Stream.of(spanish ? "Enero" : "January", spanish ? "Mayo" : "May", spanish ? "Diciembre" : "December")
                        .allMatch(month -> has(words, month))),
                () -> assertTrue(has(words, spanish ? "Antes del ciclo laboral" : "Before the work cycle")));
    }
}
