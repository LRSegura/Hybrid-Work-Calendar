package com.github.lrsegura.hybridworkcalendar.domain;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import com.github.lrsegura.hybridworkcalendar.domain.PlanningHorizon.DayPhase;
import com.github.lrsegura.hybridworkcalendar.domain.PlanningHorizon.ReferenceProblem;
import com.github.lrsegura.hybridworkcalendar.domain.VacationOutcome.Problem;
import com.github.lrsegura.hybridworkcalendar.domain.VacationResult.WorkModeDays;
import com.github.lrsegura.hybridworkcalendar.domain.VacationSearch.RangeProblem;

/** RF-25: what can be planned as of a date, with expected dates taken from the calendar by hand. */
class PlanningHorizonTest {

    /** A Tuesday. */
    private static final PlanningHorizon JUNE_15 = Horizons.asOf("2027-06-15");
    /** On-site from July 5 to 9, and every four weeks. */
    private static final WorkSchedule JULY_4 = new WorkSchedule(LocalDate.of(2027, 7, 4), 3, 1);
    private static final HolidayCalendar NONE = HolidayCalendar.empty();

    private static LocalDate june(int day) {
        return LocalDate.of(2027, 6, day);
    }

    private static LocalDate july(int day) {
        return LocalDate.of(2027, 7, day);
    }

    // ---- F01 -------------------------------------------------------------------------------

    @ParameterizedTest(name = "as of {0}")
    @CsvSource({
            "2027-06-15, 2027-06", "2027-12-31, 2027-12", "2028-01-01, 2028-01", "2028-02-29, 2028-02", "2028-03-01, 2028-03"})
    @DisplayName("F01 today can be planned and yesterday cannot, over months, years and the leap day")
    void inclusive(LocalDate today, YearMonth month) {
        PlanningHorizon horizon = new PlanningHorizon(today);
        assertAll(
                () -> assertFalse(horizon.includes(today.minusDays(1))),
                () -> assertTrue(horizon.includes(today)),
                () -> assertTrue(horizon.includes(today.plusDays(1))),
                () -> assertEquals(month, horizon.firstMonth()),
                () -> assertFalse(horizon.includes(month.minusMonths(1))),
                () -> assertTrue(horizon.includes(month)),
                () -> assertEquals(month, horizon.clamp(month.minusMonths(14))),
                () -> assertEquals(month.plusMonths(3), horizon.clamp(month.plusMonths(3))));
    }

    @Test
    @DisplayName("F04 periods stop at the current one and at the last one, without overflow")
    void periods() {
        YearMonth last = YearMonth.of(Year.MAX_VALUE - 1, 12);
        assertAll(
                () -> assertEquals(Optional.empty(), JUNE_15.monthFrom(YearMonth.of(2027, 6), -1)),
                () -> assertEquals(Optional.of(YearMonth.of(2027, 6)), JUNE_15.monthFrom(YearMonth.of(2027, 7), -1)),
                () -> assertEquals(Optional.of(YearMonth.of(2027, 7)), JUNE_15.monthFrom(YearMonth.of(2027, 6), 1)),
                () -> assertEquals(Optional.empty(), JUNE_15.yearFrom(YearMonth.of(2027, 9), -1)),
                () -> assertEquals(Optional.of(YearMonth.of(2027, 6)), JUNE_15.yearFrom(YearMonth.of(2028, 3), -1), "March 2027 is over"),
                () -> assertEquals(Optional.of(YearMonth.of(2027, 9)), JUNE_15.yearFrom(YearMonth.of(2028, 9), -1)),
                () -> assertEquals(Optional.of(YearMonth.of(2028, 3)), JUNE_15.yearFrom(YearMonth.of(2029, 3), -1)),
                () -> assertEquals(Optional.empty(), JUNE_15.monthFrom(last, 1)),
                () -> assertEquals(Optional.empty(), JUNE_15.yearFrom(last, 1)),
                () -> assertEquals(Optional.of(last.minusMonths(1)), JUNE_15.monthFrom(last, -1)));
    }

    // ---- F02 and F03 -----------------------------------------------------------------------

    @ParameterizedTest(name = "on {0}, the week of {1}: {2}")
    @CsvSource({
            // Wednesday June 16, 2027.
            "2027-06-16, 2027-06-06, false", "2027-06-16, 2027-06-13, true", "2027-06-16, 2027-06-20, true",
            // Friday, Saturday and Sunday of the same weeks.
            "2027-06-18, 2027-06-13, true", "2027-06-19, 2027-06-13, false", "2027-06-19, 2027-06-20, true",
            "2027-06-20, 2027-06-20, true",
            // The week of December 27, 2026, on Friday January 1, 2027, and the day after.
            "2027-01-01, 2026-12-27, true", "2027-01-02, 2026-12-27, false"})
    @DisplayName("F02 a week is a new reference while a Monday to Friday of it is left, whatever its year")
    void referenceWeeks(LocalDate today, LocalDate weekStart, boolean eligible) {
        PlanningHorizon horizon = new PlanningHorizon(today);
        assertAll(
                () -> assertEquals(eligible, horizon.isReferenceWeek(weekStart)),
                () -> assertEquals(eligible ? Optional.empty() : Optional.of(ReferenceProblem.WEEK_PAST),
                        horizon.problemOfNew(new WorkSchedule(weekStart, 3, 1))));
        weekStart.datesUntil(weekStart.plusWeeks(1)).forEach(date ->
                assertEquals(eligible && !date.isBefore(today), horizon.canSelectWeekOf(date), date::toString));
    }

    @Test
    @DisplayName("F03 the on-site day of a new single-day cycle must be left too; the other types have no such day")
    void singleDay() {
        // Thursday June 17: Wednesday is over, Thursday and Friday are not.
        PlanningHorizon thursday = Horizons.asOf("2027-06-17");
        assertAll(
                () -> assertEquals(Optional.of(ReferenceProblem.ON_SITE_DAY_PAST),
                        thursday.problemOfNew(WorkSchedule.singleDayEveryFourWeeks(june(13), DayOfWeek.WEDNESDAY))),
                () -> assertEquals(Optional.empty(),
                        thursday.problemOfNew(WorkSchedule.singleDayEveryFourWeeks(june(13), DayOfWeek.THURSDAY))),
                () -> assertEquals(Optional.empty(),
                        thursday.problemOfNew(WorkSchedule.singleDayEveryFourWeeks(june(20), DayOfWeek.WEDNESDAY))),
                () -> assertEquals(Optional.of(ReferenceProblem.WEEK_PAST),
                        thursday.problemOfNew(WorkSchedule.singleDayEveryFourWeeks(june(6), DayOfWeek.FRIDAY))),
                () -> assertEquals(Optional.empty(), thursday.problemOfNew(WorkSchedule.fullyRemote())));
    }

    // ---- F05 -------------------------------------------------------------------------------

    private static List<LocalDate> assigned(WorkSchedule schedule, PlanningHorizon horizon, WorkMode mode, String first,
            String last) {
        return LocalDate.parse(first).datesUntil(LocalDate.parse(last).plusDays(1))
                .filter(date -> horizon.workModeOf(date, schedule).equals(Optional.of(mode))).toList();
    }

    @Test
    @DisplayName("F05 the plan's example: nothing before July 5, on-site that week and that of August 2, remote between")
    void workedExample() {
        List<LocalDate> onSite = new ArrayList<>(july(5).datesUntil(july(10)).toList());
        onSite.addAll(LocalDate.of(2027, 8, 2).datesUntil(LocalDate.of(2027, 8, 7)).toList());
        assertAll(
                () -> assertEquals(onSite, assigned(JULY_4, JUNE_15, WorkMode.ON_SITE, "2027-01-01", "2027-08-27")),
                () -> assertEquals(july(12), assigned(JULY_4, JUNE_15, WorkMode.REMOTE, "2027-01-01", "2027-08-27").getFirst()),
                () -> assertEquals(15 + 15, assigned(JULY_4, JUNE_15, WorkMode.REMOTE, "2027-01-01", "2027-08-27").size()),
                () -> assertEquals(DayPhase.PAST, JUNE_15.phaseOf(june(14), JULY_4)),
                () -> assertEquals(DayPhase.BEFORE_CYCLE, JUNE_15.phaseOf(june(15), JULY_4)),
                () -> assertEquals(DayPhase.BEFORE_CYCLE, JUNE_15.phaseOf(july(3), JULY_4)),
                () -> assertEquals(DayPhase.OPEN, JUNE_15.phaseOf(july(4), JULY_4)),
                () -> assertEquals(Optional.empty(), JUNE_15.workModeOf(july(4), JULY_4), "a Sunday"));
    }

    @Test
    @DisplayName("F05 opened on July 14, the same cycle is in its first remote week, not at its start")
    void phaseIsKept() {
        PlanningHorizon later = Horizons.asOf("2027-07-14");
        assertAll(
                () -> assertEquals(List.of(), assigned(JULY_4, later, WorkMode.ON_SITE, "2027-07-01", "2027-07-31")),
                () -> assertEquals(july(14), assigned(JULY_4, later, WorkMode.REMOTE, "2027-07-01", "2027-07-31").getFirst()),
                () -> assertEquals(LocalDate.of(2027, 8, 2),
                        assigned(JULY_4, later, WorkMode.ON_SITE, "2027-07-01", "2027-12-31").getFirst()));
    }

    @ParameterizedTest(name = "{0} remote + {1} on-site")
    @CsvSource({"3, 1", "2, 2", "1, 1", "5, 3", "52, 52"})
    @DisplayName("F05 within the coverage every pattern keeps the classification of the domain; without a cycle there is none")
    void anyPattern(int remote, int onSite) {
        WorkSchedule schedule = new WorkSchedule(LocalDate.of(2025, 3, 2), remote, onSite);
        for (LocalDate date = june(1); date.isBefore(LocalDate.of(2029, 1, 1)); date = date.plusDays(1)) {
            LocalDate day = date;
            assertEquals(Optional.ofNullable(Horizons.expectedMode(date, schedule, june(15))),
                    JUNE_15.workModeOf(date, schedule), day::toString);
            assertEquals(Optional.empty(), JUNE_15.workModeOf(date, WorkSchedule.fullyOnSite()));
            assertEquals(Optional.empty(), JUNE_15.workModeOf(date, null));
        }
    }

    @ParameterizedTest(name = "{0} to {1}: {2}")
    @CsvSource({
            "2027-06-01, 2027-06-30, false", "2027-07-01, 2027-07-04, false", "2027-07-01, 2027-07-05, true",
            "2027-01-01, 2027-12-31, true", "2026-01-01, 2026-12-31, false"})
    @DisplayName("F12 a period has work to export only if a workday of the cycle is left in it")
    void assignsBetween(LocalDate first, LocalDate last, boolean expected) {
        assertAll(
                () -> assertEquals(expected, JUNE_15.assignsBetween(first, last, JULY_4)),
                () -> assertFalse(JUNE_15.assignsBetween(first, last, WorkSchedule.fullyRemote())),
                // On Saturday July 31 nothing is left of July.
                () -> assertFalse(Horizons.asOf("2027-07-31").assignsBetween(july(1), july(31), JULY_4)));
    }

    // ---- Vacations -------------------------------------------------------------------------

    private static VacationOutcome vacation(LocalDate start, int days, PlanningHorizon horizon) {
        return VacationCalculator.calculate(new VacationRequest(start, days), NONE, JULY_4, horizon);
    }

    @Nested
    @DisplayName("Vacations")
    class Vacations {

        @Test
        @DisplayName("F08 a new vacation starts today or later; other problems are told as before")
        void newStarts() {
            HolidayCalendar registered = HolidayCalendar.of(List.of(new Holiday(june(16), ""), new CompanyDayOff(june(16), ""),
                    new CompanyDayOff(june(17), "")));
            List<VacationOutcome> outcomes = List.of(june(14), june(15), june(16), june(17), june(19)).stream()
                    .map(date -> VacationCalculator.calculateNew(new VacationRequest(date, 3), registered, null, JUNE_15)).toList();
            assertAll(
                    () -> assertEquals(new VacationOutcome.Invalid(new VacationRequest(june(14), 3), Problem.START_IN_PAST), outcomes.get(0)),
                    () -> assertInstanceOf(VacationResult.class, outcomes.get(1), "today"),
                    () -> assertEquals(Problem.START_ON_HOLIDAY, ((VacationOutcome.Invalid) outcomes.get(2)).problem()),
                    () -> assertEquals(Problem.START_ON_COMPANY_DAY, ((VacationOutcome.Invalid) outcomes.get(3)).problem()),
                    () -> assertEquals(Problem.START_ON_WEEKEND, ((VacationOutcome.Invalid) outcomes.get(4)).problem()));
        }

        @Test
        @DisplayName("F08 a saved vacation keeps its dates while it goes on, and is completed on the day of return")
        void ongoing() {
            // Ten days from Monday June 7: until Friday the 18th, back on Monday the 21st.
            VacationResult before = (VacationResult) vacation(june(7), 10, Horizons.asOf("2027-06-01"));
            VacationResult during = (VacationResult) vacation(june(7), 10, JUNE_15);
            assertAll(
                    () -> assertEquals(before, during),
                    () -> assertEquals(june(18), during.end()),
                    () -> assertEquals(june(21), during.returnToWork()),
                    () -> assertFalse(during.isInProgress(Horizons.asOf("2027-06-06"))),
                    () -> assertTrue(during.isInProgress(Horizons.asOf("2027-06-07"))),
                    () -> assertTrue(during.isInProgress(Horizons.asOf("2027-06-20")), "the weekend before the return"),
                    () -> assertFalse(during.isCompleted(Horizons.asOf("2027-06-20"))),
                    () -> assertTrue(during.isCompleted(Horizons.asOf("2027-06-21"))),
                    () -> assertFalse(during.isInProgress(Horizons.asOf("2027-06-21"))));
        }

        @Test
        @DisplayName("F09 the work modes are counted only if the cycle covers every day of the vacation")
        void metrics() {
            assertAll(
                    () -> assertEquals(Optional.empty(), ((VacationResult) vacation(june(21), 5, JUNE_15)).workModeDays(), "before the cycle"),
                    () -> assertEquals(Optional.empty(), ((VacationResult) vacation(june(21), 11, JUNE_15)).workModeDays(), "across July 4"),
                    () -> assertEquals(july(5), ((VacationResult) vacation(june(21), 11, JUNE_15)).end(), "the dates are known all the same"),
                    () -> assertEquals(Optional.of(new WorkModeDays(5, 5)), ((VacationResult) vacation(july(5), 10, JUNE_15)).workModeDays()),
                    () -> assertEquals(Optional.empty(),
                            ((VacationResult) vacation(july(5), 10, Horizons.asOf("2027-07-06"))).workModeDays(), "one day is past"),
                    () -> assertEquals(Optional.of(new WorkModeDays(0, 5)),
                            ((VacationResult) vacation(july(12), 5, JUNE_15)).workModeDays(), "zero is a count"));
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(VacationObjective.class)
        @DisplayName("F10 no start is past, and only the objective of on-site days leaves out those it cannot count")
        void searchCandidates(VacationObjective objective) {
            List<LocalDate> starts = new VacationSearch(june(1), july(16), 5, objective).run(NONE, JULY_4, JUNE_15).stream()
                    .map(VacationResult::start).toList();
            List<LocalDate> expected = (objective == VacationObjective.ON_SITE_DAYS ? july(5) : june(15))
                    .datesUntil(july(17)).filter(NONE::isWorkingDay).toList();
            assertAll(
                    () -> assertEquals(expected.size(), starts.size()),
                    () -> assertEquals(Set.copyOf(expected), Set.copyOf(starts)));
        }

        @Test
        @DisplayName("F10 between equal vacations, a known count goes first, zero too, then the unknown ones by date")
        void unknownIsNotZero() {
            // Five days from a Monday: nine days off each. On-site known for July 5 (5), 12 and 19 (0).
            List<LocalDate> mondays = new VacationSearch(june(15), july(23), 5, VacationObjective.CONTINUOUS_DAYS_OFF)
                    .run(NONE, JULY_4, JUNE_15).stream().filter(result -> result.continuousDaysOff() == 9)
                    .map(VacationResult::start).toList();
            assertEquals(List.of(july(5), july(12), july(19), june(21), june(28)), mondays);
        }

        @Test
        @DisplayName("F10 a range cannot start before today, and may start today")
        void ranges() {
            assertAll(
                    () -> assertEquals(Optional.of(RangeProblem.STARTS_IN_PAST), VacationSearch.rangeProblem(june(14), june(30), JUNE_15)),
                    () -> assertEquals(Optional.empty(), VacationSearch.rangeProblem(june(15), june(30), JUNE_15)),
                    () -> assertEquals(Optional.of(RangeProblem.REVERSED), VacationSearch.rangeProblem(june(14), june(1), JUNE_15)));
        }
    }

    @Test
    @DisplayName("F05 the overlay marks nothing on a past date")
    void overlay() {
        CalendarOverlay overlay = new CalendarOverlay(HolidayCalendar.of(List.of(new Holiday(june(14), ""), new Holiday(june(16), ""))),
                Optional.of((VacationResult) vacation(june(7), 10, JUNE_15)));
        assertAll(
                () -> assertEquals(CalendarOverlay.DayStatus.NONE, overlay.statusOf(june(14), JUNE_15)),
                () -> assertEquals(CalendarOverlay.VacationDay.CHARGED, overlay.statusOf(june(15), JUNE_15).vacation()),
                () -> assertTrue(overlay.statusOf(june(16), JUNE_15).holiday().isPresent()),
                () -> assertThrows(NullPointerException.class, () -> new PlanningHorizon(null)));
    }
}
