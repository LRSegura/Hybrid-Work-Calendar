package com.github.lrsegura.hybridworkcalendar.domain;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.Year;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * Statistics of a period (RF-26). The expected values are counted by hand on the calendar: February
 * 2027 begins on a Monday and has four whole weeks from Monday to Friday.
 */
class WorkScheduleStatisticsTest {

    private static final LocalDate JANUARY_31 = LocalDate.of(2027, 1, 31);
    private static final YearMonth FEBRUARY = YearMonth.of(2027, 2);
    private static final PlanningHorizon FROM_JANUARY_31 = new PlanningHorizon(JANUARY_31);
    /** On-site from February 1 to 5. */
    private static final WorkSchedule WEEKLY_3X1 = new WorkSchedule(JANUARY_31, 3, 1);
    /** On-site on February 3 only. */
    private static final WorkSchedule WEDNESDAY = WorkSchedule.singleDayEveryFourWeeks(JANUARY_31, DayOfWeek.WEDNESDAY);

    private static LocalDate february(int day) {
        return FEBRUARY.atDay(day);
    }

    private static WorkScheduleStatistics counts(int onSiteDays, int remoteDays, int onSiteWeeks, int remoteWeeks) {
        return new WorkScheduleStatistics(onSiteDays, remoteDays, onSiteWeeks, remoteWeeks);
    }

    private static CalendarOverlay days(RegisteredDay... days) {
        return new CalendarOverlay(HolidayCalendar.of(List.of(days)), Optional.empty());
    }

    /** The registered days with a vacation that spends some working days from a start. */
    private static CalendarOverlay with(CalendarOverlay overlay, LocalDate start, int count) {
        return new CalendarOverlay(overlay.holidays(), Optional.of((VacationResult) VacationCalculator.calculate(
                new VacationRequest(start, count), overlay.holidays(), null, Horizons.EVERYTHING)));
    }

    private static WorkScheduleStatistics month(YearMonth month, WorkSchedule schedule, PlanningHorizon horizon,
            CalendarOverlay overlay) {
        return WorkScheduleStatistics.ofMonth(month, schedule, horizon, overlay).orElseThrow();
    }

    private static WorkScheduleStatistics february(WorkSchedule schedule, CalendarOverlay overlay) {
        return month(FEBRUARY, schedule, FROM_JANUARY_31, overlay);
    }

    private static WorkScheduleStatistics year(int year, WorkSchedule schedule, PlanningHorizon horizon, CalendarOverlay overlay) {
        return WorkScheduleStatistics.ofYear(Year.of(year), schedule, horizon, overlay).orElseThrow();
    }

    @Test
    @DisplayName("Weekly cycle: whole month, a month begun, registered days, saved vacations, and a cycle that begins later")
    void weekly() {
        CalendarOverlay both = days(new Holiday(february(1), ""), new CompanyDayOff(february(2), ""));
        CalendarOverlay twice = days(new Holiday(february(1), ""), new CompanyDayOff(february(1), ""),
                new CompanyDayOff(february(2), ""));
        assertAll(
                () -> assertEquals(counts(5, 15, 1, 3), february(WEEKLY_3X1, CalendarOverlay.NONE)),
                () -> assertEquals(20, february(WEEKLY_3X1, CalendarOverlay.NONE).totalDays()),
                () -> assertEquals(counts(3, 15, 1, 3),
                        month(FEBRUARY, WEEKLY_3X1, new PlanningHorizon(february(3)), CalendarOverlay.NONE)),
                () -> assertEquals(counts(1, 15, 1, 3), february(WEEKLY_3X1, with(both, february(3), 2))),
                () -> assertEquals(counts(1, 15, 1, 3), february(WEEKLY_3X1, with(twice, february(3), 2)), "excluded once"),
                () -> assertEquals(counts(0, 15, 0, 3), february(WEEKLY_3X1, with(CalendarOverlay.NONE, february(1), 5))),
                () -> assertEquals(counts(0, 0, 0, 0), february(WEEKLY_3X1, with(CalendarOverlay.NONE, february(1), 20))),
                () -> assertEquals(counts(0, 0, 0, 0),
                        february(new WorkSchedule(LocalDate.of(2027, 3, 7), 3, 1), CalendarOverlay.NONE)));
    }

    @Test
    @DisplayName("One on-site day: its week is on-site although it has remote days, and remote once that day does not count")
    void singleDay() {
        assertAll(
                () -> assertEquals(counts(1, 19, 1, 3), february(WEDNESDAY, CalendarOverlay.NONE)),
                () -> assertEquals(counts(0, 19, 0, 4), february(WEDNESDAY, days(new CompanyDayOff(february(3), "")))),
                () -> assertEquals(counts(0, 19, 0, 4), february(WEDNESDAY, with(CalendarOverlay.NONE, february(3), 1))),
                () -> assertEquals(counts(1, 15, 1, 3), february(WEDNESDAY, days(new Holiday(february(1), ""),
                        new Holiday(february(2), ""), new Holiday(february(4), ""), new Holiday(february(5), "")))),
                () -> assertEquals(counts(0, 15, 0, 3), february(WEDNESDAY, with(CalendarOverlay.NONE, february(1), 5)),
                        "a week without days is neither"));
    }

    @ParameterizedTest
    @EnumSource(value = DayOfWeek.class, names = {"SATURDAY", "SUNDAY"}, mode = EnumSource.Mode.EXCLUDE)
    @DisplayName("Every on-site day gives one on-site day in February")
    void everyOnSiteDay(DayOfWeek day) {
        assertEquals(counts(1, 19, 1, 3),
                february(WorkSchedule.singleDayEveryFourWeeks(JANUARY_31, day), CalendarOverlay.NONE));
    }

    @ParameterizedTest(name = "{0} remote and {1} on-site")
    @CsvSource({"2, 2, 10, 10, 2, 2", "1, 1, 10, 10, 2, 2", "1, 3, 15, 5, 3, 1", "52, 52, 20, 0, 4, 0", "52, 1, 5, 15, 1, 3"})
    @DisplayName("Other weekly cycles, one with a single work mode in the month")
    void otherCycles(int remote, int onSite, int onSiteDays, int remoteDays, int onSiteWeeks, int remoteWeeks) {
        assertEquals(counts(onSiteDays, remoteDays, onSiteWeeks, remoteWeeks),
                february(new WorkSchedule(JANUARY_31, remote, onSite), CalendarOverlay.NONE));
    }

    @Test
    @DisplayName("Without a hybrid cycle there is nothing to count, which is not zero")
    void unavailable() {
        List<WorkSchedule> none = new ArrayList<>(List.of(WorkSchedule.fullyOnSite(), WorkSchedule.fullyRemote()));
        none.add(null);
        for (WorkSchedule schedule : none) {
            assertEquals(Optional.empty(),
                    WorkScheduleStatistics.ofMonth(FEBRUARY, schedule, FROM_JANUARY_31, CalendarOverlay.NONE));
            assertEquals(Optional.empty(),
                    WorkScheduleStatistics.ofYear(Year.of(2027), schedule, FROM_JANUARY_31, CalendarOverlay.NONE));
        }
    }

    @Test
    @DisplayName("A week split between months is counted in each by its dates there, and once in the year, as on-site")
    void splitWeek() {
        LocalDate august29 = LocalDate.of(2027, 8, 29);
        WorkSchedule wednesday = WorkSchedule.singleDayEveryFourWeeks(august29, DayOfWeek.WEDNESDAY);
        PlanningHorizon horizon = new PlanningHorizon(august29);
        assertAll(
                () -> assertEquals(counts(0, 2, 0, 1), month(YearMonth.of(2027, 8), wednesday, horizon, CalendarOverlay.NONE)),
                // On-site on September 1 and 29; the weeks between them are remote.
                () -> assertEquals(counts(2, 20, 2, 3), month(YearMonth.of(2027, 9), wednesday, horizon, CalendarOverlay.NONE)),
                // Also on October 27, November 24 and December 22, in the 18 weeks up to that of December 26.
                () -> assertEquals(counts(5, 85, 5, 13), year(2027, wednesday, horizon, CalendarOverlay.NONE)));
    }

    @Test
    @DisplayName("A year counts each week once, also the one that began in the year before, and as many days as its months")
    void year() {
        WorkSchedule weekly2x2 = new WorkSchedule(LocalDate.of(2026, 12, 27), 2, 2);
        PlanningHorizon newYear = new PlanningHorizon(LocalDate.of(2027, 1, 1));
        assertEquals(counts(131, 130, 27, 26), year(2027, weekly2x2, newYear, CalendarOverlay.NONE));
        List<WorkScheduleStatistics> months = List.of(Month.values()).stream()
                .map(month -> month(YearMonth.of(2027, month), weekly2x2, newYear, CalendarOverlay.NONE)).toList();
        assertAll(
                () -> assertEquals(131, months.stream().mapToInt(WorkScheduleStatistics::onSiteDays).sum()),
                () -> assertEquals(130, months.stream().mapToInt(WorkScheduleStatistics::remoteDays).sum()),
                () -> assertTrue(months.stream().mapToInt(month -> month.onSiteWeeks() + month.remoteWeeks()).sum() > 53,
                        "a week of two months is in both"));
    }

    @Test
    @DisplayName("December and January share the week of December 27; six calendar rows and a leap day count their own dates only")
    void monthBoundaries() {
        WorkSchedule december27 = new WorkSchedule(LocalDate.of(2026, 12, 27), 3, 1);
        PlanningHorizon from = new PlanningHorizon(LocalDate.of(2026, 12, 27));
        assertAll(
                () -> assertEquals(counts(4, 0, 1, 0), month(YearMonth.of(2026, 12), december27, from, CalendarOverlay.NONE)),
                // January 1, and 25 to 29.
                () -> assertEquals(counts(6, 15, 2, 3), month(YearMonth.of(2027, 1), december27, from, CalendarOverlay.NONE)),
                // May 1, 2027 is a Saturday: on-site on 3 to 7 and on Monday 31.
                () -> assertEquals(counts(6, 15, 2, 3), month(YearMonth.of(2027, 5),
                        new WorkSchedule(LocalDate.of(2027, 5, 2), 3, 1), from, CalendarOverlay.NONE)),
                // On-site on February 1 to 4, 14 to 18, 28 and 29, 2028.
                () -> assertEquals(counts(11, 10, 3, 2), month(YearMonth.of(2028, 2),
                        new WorkSchedule(LocalDate.of(2028, 1, 30), 1, 1), from, CalendarOverlay.NONE)));
    }

    @Test
    @DisplayName("Of a vacation only the days of the period count, and only those left if it goes on")
    void vacations() {
        // Friday February 26 and March 1 to 4.
        CalendarOverlay crossing = with(CalendarOverlay.NONE, february(26), 5);
        assertAll(
                () -> assertEquals(counts(5, 14, 1, 3), february(WEEKLY_3X1, crossing)),
                // On-site on March 5 and 29 to 31.
                () -> assertEquals(counts(4, 15, 2, 3),
                        month(YearMonth.of(2027, 3), WEEKLY_3X1, FROM_JANUARY_31, crossing)),
                () -> assertEquals(counts(2, 15, 1, 3), month(FEBRUARY, WEEKLY_3X1, new PlanningHorizon(february(3)),
                        with(CalendarOverlay.NONE, february(1), 3))));
    }

    @Test
    @DisplayName("Days registered on a weekend and the days off around a vacation change nothing; a holiday lengthens a vacation")
    void nonWorkingDays() {
        assertAll(
                () -> assertEquals(counts(5, 15, 1, 3), february(WEEKLY_3X1,
                        days(new Holiday(february(6), ""), new CompanyDayOff(february(7), "")))),
                () -> assertEquals(counts(4, 15, 1, 3), february(WEEKLY_3X1, with(CalendarOverlay.NONE, february(5), 1))),
                // Thursday 4 is off, so the third day is spent on Monday 8.
                () -> assertEquals(counts(2, 14, 1, 3), february(WEEKLY_3X1,
                        with(days(new Holiday(february(4), "")), february(3), 3))));
    }

    @Test
    @DisplayName("A cycle that began long ago keeps its phase, and far years are counted to their last day")
    void farPeriods() {
        assertAll(
                // 104 weeks, or 26 cycles, before January 31, 2027.
                () -> assertEquals(counts(5, 15, 1, 3),
                        february(new WorkSchedule(LocalDate.of(2025, 2, 2), 3, 1), CalendarOverlay.NONE)),
                () -> assertEquals(counts(0, 0, 0, 0), month(YearMonth.of(2026, 12), WEEKLY_3X1, FROM_JANUARY_31,
                        CalendarOverlay.NONE), "a period that is over"));
        for (int far : new int[] {9999, Year.MAX_VALUE - 1, Year.MAX_VALUE}) {
            long weekdays = 0;
            for (int day = 1; day <= Year.of(far).length(); day++) {
                weekdays += Year.of(far).atDay(day).getDayOfWeek().getValue() <= 5 ? 1 : 0;
            }
            assertEquals(weekdays, year(far, WEEKLY_3X1, FROM_JANUARY_31, CalendarOverlay.NONE).totalDays());
        }
    }

    @ParameterizedTest(name = "{0} on-site and {1} remote")
    @CsvSource({"5, 15, 1, 3, 250", "5, 10, 1, 2, 333", "10, 5, 2, 1, 667", "1, 5, 1, 1, 167", "0, 7, 0, 2, 0",
            "7, 0, 2, 0, 1000", "1, 261, 1, 52, 4", "261, 1, 53, 0, 996"})
    @DisplayName("The on-site part in thousandths")
    void share(int onSiteDays, int remoteDays, int onSiteWeeks, int remoteWeeks, int thousandths) {
        assertEquals(thousandths, counts(onSiteDays, remoteDays, onSiteWeeks, remoteWeeks).onSiteThousandths());
    }

    @ParameterizedTest(name = "{0}, {1}, {2}, {3}: {4}")
    @CsvSource({"0, 7, 0, 0, days without weeks", "0, 1, 0, 0, one day without a week",
            "6, 0, 1, 0, six on-site days in a week", "0, 6, 0, 1, six remote days in a week",
            "5, 1, 1, 0, six days in a mixed week", "6, 4, 1, 1, six on-site days in one of two weeks",
            "1, 1, 1, 2, more remote weeks than days", "0, 0, 0, 1, a week without days",
            // Wrapped around, the total would be negative, and five times the weeks a small number.
            "2147483647, 1, 429496730, 1, a total beyond an int", "1, 2147483647, 1, 429496730, a total beyond an int",
            "2147483647, 0, 1, 0, a week of all days", "-1, 1, 0, 1, a negative count hidden in the total"})
    @DisplayName("Weeks that cannot hold their days, of which each has five at most, are refused")
    void weeksWithoutRoom(int onSiteDays, int remoteDays, int onSiteWeeks, int remoteWeeks, String reason) {
        assertThrows(IllegalArgumentException.class, () -> counts(onSiteDays, remoteDays, onSiteWeeks, remoteWeeks), reason);
    }

    @ParameterizedTest(name = "{0}, {1}, {2}, {3}: {4}")
    @CsvSource({"0, 0, 0, 0, nothing counts", "1, 0, 1, 0, a partial on-site week", "0, 1, 0, 1, a partial remote week",
            "1, 4, 1, 0, a mixed week", "1, 3, 1, 0, a partial mixed week", "5, 15, 1, 3, a month of 3x1",
            "1, 19, 1, 3, a month with one on-site day", "131, 130, 27, 26, a year of 2x2",
            "2147483647, 0, 429496730, 0, the largest total"})
    @DisplayName("Partial and mixed weeks are accepted: remote days may all be in on-site weeks")
    void weeksWithRoom(int onSiteDays, int remoteDays, int onSiteWeeks, int remoteWeeks, String reason) {
        assertEquals(onSiteDays + remoteDays, counts(onSiteDays, remoteDays, onSiteWeeks, remoteWeeks).totalDays(), reason);
    }

    @Test
    @DisplayName("Counts that cannot be of the same days, missing inputs, and the part of no days are refused")
    void contract() {
        for (int[] wrong : new int[][] {{-1, 0, 0, 0}, {0, -1, 0, 0}, {1, 0, 0, 0}, {1, 0, 2, 0}, {0, 0, 1, 0},
                {0, 1, 0, 2}, {5, 5, -1, 1}, {5, 5, 1, -1}}) {
            assertThrows(IllegalArgumentException.class, () -> counts(wrong[0], wrong[1], wrong[2], wrong[3]));
        }
        assertAll(
                () -> assertThrows(IllegalStateException.class, () -> counts(0, 0, 0, 0).onSiteThousandths()),
                () -> assertThrows(NullPointerException.class, () -> month(null, WEEKLY_3X1, FROM_JANUARY_31, CalendarOverlay.NONE)),
                () -> assertThrows(NullPointerException.class, () -> month(FEBRUARY, null, null, CalendarOverlay.NONE)),
                () -> assertThrows(NullPointerException.class, () -> february(WEEKLY_3X1, null)));
    }
}
