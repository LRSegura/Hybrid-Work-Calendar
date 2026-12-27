package com.github.lrsegura.hybridworkcalendar.export;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;
import java.util.Optional;
import java.util.Locale;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.github.lrsegura.hybridworkcalendar.domain.Horizons;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;

/** The captured period and schedule of an export, its title and its suggested file name. */
class CalendarExportRequestTest {

    private static final WorkSchedule WEEKLY_3X1 = new WorkSchedule(LocalDate.of(2027, 1, 3), 3, 1);

    @Test
    @DisplayName("A month export keeps its month, year and schedule, and is titled in English")
    void month() {
        CalendarExportRequest request = CalendarExportRequest.forMonth(YearMonth.of(2027, 1), WEEKLY_3X1, Horizons.EVERYTHING);
        assertAll(
                () -> assertEquals(ExportScope.MONTH, request.getScope()),
                () -> assertEquals(YearMonth.of(2027, 1), request.getMonth()),
                () -> assertEquals(Year.of(2027), request.getYear()),
                () -> assertEquals(Optional.of(WEEKLY_3X1), request.getSchedule()),
                () -> assertEquals("January 2027", request.getPeriodTitle()),
                () -> assertEquals("work-calendar-2027-01.pdf", request.getDefaultFileName()));
    }

    @Test
    @DisplayName("A year export has no single month")
    void year() {
        CalendarExportRequest request = CalendarExportRequest.forYear(Year.of(2027), WEEKLY_3X1, Horizons.EVERYTHING);
        assertAll(
                () -> assertEquals(ExportScope.YEAR, request.getScope()),
                () -> assertEquals(Year.of(2027), request.getYear()),
                () -> assertEquals("2027", request.getPeriodTitle()),
                () -> assertEquals("work-calendar-2027.pdf", request.getDefaultFileName()),
                () -> assertThrows(IllegalStateException.class, request::getMonth));
    }

    @Test
    @DisplayName("File names pad the month and do not depend on the locale")
    void fileNamesIgnoreLocale() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"));
            assertAll(
                    () -> assertEquals("work-calendar-2026-12.pdf",
                            CalendarExportRequest.forMonth(YearMonth.of(2026, 12), WEEKLY_3X1, Horizons.EVERYTHING).getDefaultFileName()),
                    () -> assertEquals("work-calendar-2024-02.pdf",
                            CalendarExportRequest.forMonth(YearMonth.of(2024, 2), WEEKLY_3X1, Horizons.EVERYTHING).getDefaultFileName()),
                    () -> assertEquals("February 2024",
                            CalendarExportRequest.forMonth(YearMonth.of(2024, 2), WEEKLY_3X1, Horizons.EVERYTHING).getPeriodTitle()));
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    @DisplayName("An export needs a period and an active schedule")
    void requiresValues() {
        assertAll(
                () -> assertThrows(NullPointerException.class, () -> CalendarExportRequest.forMonth(YearMonth.of(2027, 1), null, Horizons.EVERYTHING)),
                () -> assertThrows(NullPointerException.class, () -> CalendarExportRequest.forYear(Year.of(2027), null, Horizons.EVERYTHING)),
                () -> assertThrows(NullPointerException.class, () -> CalendarExportRequest.forMonth(null, WEEKLY_3X1, Horizons.EVERYTHING)),
                () -> assertThrows(NullPointerException.class, () -> CalendarExportRequest.forYear(null, WEEKLY_3X1, Horizons.EVERYTHING)));
    }

    @Test
    @DisplayName("Requests are values: equal for the same period and schedule")
    void equality() {
        WorkSchedule singleDay = WorkSchedule.singleDayEveryFourWeeks(LocalDate.of(2026, 11, 29), DayOfWeek.WEDNESDAY);
        CalendarExportRequest january = CalendarExportRequest.forMonth(YearMonth.of(2027, 1), WEEKLY_3X1, Horizons.EVERYTHING);
        assertAll(
                () -> assertEquals(january, CalendarExportRequest.forMonth(YearMonth.of(2027, 1), WEEKLY_3X1, Horizons.EVERYTHING)),
                () -> assertEquals(january.hashCode(),
                        CalendarExportRequest.forMonth(YearMonth.of(2027, 1), WEEKLY_3X1, Horizons.EVERYTHING).hashCode()),
                () -> assertNotEquals(january, CalendarExportRequest.forMonth(YearMonth.of(2027, 1), singleDay, Horizons.EVERYTHING)),
                () -> assertNotEquals(january, CalendarExportRequest.forMonth(YearMonth.of(2027, 2), WEEKLY_3X1, Horizons.EVERYTHING)),
                () -> assertNotEquals(january, CalendarExportRequest.forYear(Year.of(2027), WEEKLY_3X1, Horizons.EVERYTHING)));
    }

    @Test
    @DisplayName("The period's first day and the day after it; names with another extension, from the same period")
    void boundsAndExtensions() {
        CalendarExportRequest february = CalendarExportRequest.forMonth(YearMonth.of(2024, 2), WEEKLY_3X1, Horizons.EVERYTHING);
        CalendarExportRequest december = CalendarExportRequest.forMonth(YearMonth.of(2027, 12), WEEKLY_3X1, Horizons.EVERYTHING);
        CalendarExportRequest year = CalendarExportRequest.forYear(Year.of(2027), WEEKLY_3X1, Horizons.EVERYTHING);
        assertAll(
                () -> assertEquals(LocalDate.of(2024, 2, 1), february.getFirstDate()),
                () -> assertEquals(LocalDate.of(2024, 3, 1), february.getEndExclusive()),
                () -> assertEquals(LocalDate.of(2028, 1, 1), december.getEndExclusive()),
                () -> assertEquals(LocalDate.of(2027, 1, 1), year.getFirstDate()),
                () -> assertEquals(LocalDate.of(2028, 1, 1), year.getEndExclusive()),
                () -> assertEquals("work-calendar-2024-02.ics", february.getDefaultFileName(".ics")),
                () -> assertEquals("work-calendar-2027.ics", year.getDefaultFileName(".ics")),
                () -> assertEquals(february.getDefaultFileName(), february.getDefaultFileName(".pdf")),
                () -> assertThrows(java.time.DateTimeException.class,
                        () -> CalendarExportRequest.forYear(Year.of(Year.MAX_VALUE), WEEKLY_3X1, Horizons.EVERYTHING).getEndExclusive()));
    }
}
