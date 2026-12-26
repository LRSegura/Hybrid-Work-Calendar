package com.github.lrsegura.hybridworkcalendar.domain;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class WorkScheduleTest {

    /** Illustrative reference from SPECIFICATION.md section 9.1: Sunday, December 13, 2026. */
    private static final LocalDate REFERENCE = LocalDate.of(2026, 12, 13);

    private static final WorkSchedule THREE_BY_ONE = new WorkSchedule(REFERENCE, 3, 1);
    private static final WorkSchedule TWO_BY_TWO = new WorkSchedule(REFERENCE, 2, 2);

    @Nested
    @DisplayName("3x1 pattern (3 remote weeks, 1 on-site week)")
    class ThreeByOnePattern {

        @ParameterizedTest(name = "T01 {0} is ON_SITE")
        @ValueSource(strings = {"2026-12-13", "2026-12-14"})
        void referenceSundayAndFollowingMondayAreOnSite(LocalDate date) {
            assertEquals(WorkMode.ON_SITE, THREE_BY_ONE.getWorkMode(date));
        }

        @ParameterizedTest(name = "T02 {0} is REMOTE")
        @ValueSource(strings = {"2026-12-21", "2026-12-28", "2027-01-04"})
        void threeWeeksAfterReferenceAreRemote(LocalDate date) {
            assertEquals(WorkMode.REMOTE, THREE_BY_ONE.getWorkMode(date));
        }

        @Test
        @DisplayName("T03 2027-01-11 starts the next on-site block")
        void fourthWeekAfterReferenceIsOnSite() {
            assertEquals(WorkMode.ON_SITE, THREE_BY_ONE.getWorkMode(LocalDate.of(2027, 1, 11)));
        }

        @ParameterizedTest(name = "T04 {0} is REMOTE")
        @ValueSource(strings = {"2026-12-07", "2026-12-12"})
        void weekBeforeReferenceIsRemote(LocalDate date) {
            assertEquals(WorkMode.REMOTE, THREE_BY_ONE.getWorkMode(date));
        }

        @Test
        @DisplayName("T05 2026-11-16 belongs to the previous on-site block")
        void fourWeeksBeforeReferenceIsOnSite() {
            assertEquals(WorkMode.ON_SITE, THREE_BY_ONE.getWorkMode(LocalDate.of(2026, 11, 16)));
        }

        @Test
        @DisplayName("T06 Saturday 2026-12-19 is ON_SITE and Sunday 2026-12-20 is REMOTE")
        void saturdayToSundayTransitionChangesWeek() {
            assertAll(
                    () -> assertEquals(WorkMode.ON_SITE, THREE_BY_ONE.getWorkMode(LocalDate.of(2026, 12, 19))),
                    () -> assertEquals(WorkMode.REMOTE, THREE_BY_ONE.getWorkMode(LocalDate.of(2026, 12, 20))));
        }

        @ParameterizedTest(name = "T10 {0} is REMOTE")
        @ValueSource(strings = {"2026-12-31", "2027-01-01"})
        void weekCrossingYearBoundaryKeepsSameMode(LocalDate date) {
            assertEquals(WorkMode.REMOTE, THREE_BY_ONE.getWorkMode(date));
        }

        @ParameterizedTest(name = "Section 5.3: week starting {0} is {1}")
        @CsvSource({
                "2026-11-15, ON_SITE",
                "2026-11-22, REMOTE",
                "2026-11-29, REMOTE",
                "2026-12-06, REMOTE",
                "2026-12-13, ON_SITE",
                "2026-12-20, REMOTE",
                "2026-12-27, REMOTE",
                "2027-01-03, REMOTE",
                "2027-01-10, ON_SITE",
                "2027-01-17, REMOTE"
        })
        void matchesSpecificationExampleForEveryDayOfWeek(LocalDate weekStart, WorkMode expected) {
            for (int day = 0; day < 7; day++) {
                LocalDate date = weekStart.plusDays(day);
                assertEquals(expected, THREE_BY_ONE.getWorkMode(date), () -> "Unexpected mode for " + date);
            }
        }
    }

    @Nested
    @DisplayName("2x2 pattern (2 remote weeks, 2 on-site weeks)")
    class TwoByTwoPattern {

        @ParameterizedTest(name = "T07 {0} is ON_SITE")
        @ValueSource(strings = {"2026-12-14", "2026-12-21"})
        void selectedRowStartsTwoOnSiteWeeks(LocalDate date) {
            assertEquals(WorkMode.ON_SITE, TWO_BY_TWO.getWorkMode(date));
        }

        @ParameterizedTest(name = "T08 {0} is REMOTE")
        @ValueSource(strings = {"2026-12-28", "2027-01-04"})
        void onSiteBlockIsFollowedByTwoRemoteWeeks(LocalDate date) {
            assertEquals(WorkMode.REMOTE, TWO_BY_TWO.getWorkMode(date));
        }

        @ParameterizedTest(name = "T09 {0} is REMOTE")
        @ValueSource(strings = {"2026-11-30", "2026-12-07"})
        void twoWeeksBeforeReferenceAreRemote(LocalDate date) {
            assertEquals(WorkMode.REMOTE, TWO_BY_TWO.getWorkMode(date));
        }

        @ParameterizedTest(name = "Section 5.4: week starting {0} is {1}")
        @CsvSource({
                "2026-11-29, REMOTE",
                "2026-12-06, REMOTE",
                "2026-12-13, ON_SITE",
                "2026-12-20, ON_SITE",
                "2026-12-27, REMOTE",
                "2027-01-03, REMOTE",
                "2027-01-10, ON_SITE",
                "2027-01-17, ON_SITE"
        })
        void matchesSpecificationExample(LocalDate weekStart, WorkMode expected) {
            assertEquals(expected, TWO_BY_TWO.getWorkMode(weekStart.plusDays(1)));
        }
    }

    @Nested
    @DisplayName("Validation")
    class Validation {

        @ParameterizedTest(name = "T11 remote weeks {0} is rejected")
        @ValueSource(ints = {0, -1, 53, Integer.MIN_VALUE, Integer.MAX_VALUE})
        void rejectsInvalidRemoteWeeks(int remoteWeeks) {
            assertThrows(IllegalArgumentException.class, () -> new WorkSchedule(REFERENCE, remoteWeeks, 1));
        }

        @ParameterizedTest(name = "T11 on-site weeks {0} is rejected")
        @ValueSource(ints = {0, -1, 53, Integer.MIN_VALUE, Integer.MAX_VALUE})
        void rejectsInvalidOnSiteWeeks(int onSiteWeeks) {
            assertThrows(IllegalArgumentException.class, () -> new WorkSchedule(REFERENCE, 3, onSiteWeeks));
        }

        @Test
        @DisplayName("T12 a Monday reference is rejected")
        void rejectsMondayReference() {
            assertThrows(IllegalArgumentException.class,
                    () -> new WorkSchedule(LocalDate.of(2026, 12, 14), 3, 1));
        }

        @ParameterizedTest(name = "T12 a {0} reference is rejected")
        @EnumSource(value = DayOfWeek.class, names = "SUNDAY", mode = EnumSource.Mode.EXCLUDE)
        void rejectsEveryNonSundayReference(DayOfWeek dayOfWeek) {
            LocalDate reference = REFERENCE.with(TemporalAdjusters.nextOrSame(dayOfWeek));
            assertThrows(IllegalArgumentException.class, () -> new WorkSchedule(reference, 3, 1));
        }

        @Test
        @DisplayName("T12 a null reference is rejected")
        void rejectsNullReference() {
            assertThrows(NullPointerException.class, () -> new WorkSchedule(null, 3, 1));
        }

        @Test
        @DisplayName("T13 a null query date is rejected explicitly")
        void rejectsNullQueryDate() {
            NullPointerException exception =
                    assertThrows(NullPointerException.class, () -> THREE_BY_ONE.getWorkMode(null));
            assertEquals("Date must not be null.", exception.getMessage());
        }

        @Test
        @DisplayName("Validation messages are in English")
        void validationMessagesAreInEnglish() {
            IllegalArgumentException weeks =
                    assertThrows(IllegalArgumentException.class, () -> new WorkSchedule(REFERENCE, 0, 1));
            IllegalArgumentException reference = assertThrows(IllegalArgumentException.class,
                    () -> new WorkSchedule(LocalDate.of(2026, 12, 14), 3, 1));
            assertAll(
                    () -> assertEquals("Remote weeks must be between 1 and 52, but was 0.", weeks.getMessage()),
                    () -> assertEquals("Reference week start must be a Sunday, but was 2026-12-14 (MONDAY).",
                            reference.getMessage()));
        }
    }

    @Nested
    @DisplayName("Boundaries and periodicity")
    class BoundariesAndPeriodicity {

        @Test
        @DisplayName("T14 1x1 pattern alternates every week")
        void oneByOneAlternatesWeekly() {
            WorkSchedule schedule = new WorkSchedule(REFERENCE, 1, 1);
            for (int week = -10; week <= 10; week++) {
                WorkMode expected = week % 2 == 0 ? WorkMode.ON_SITE : WorkMode.REMOTE;
                LocalDate date = REFERENCE.plusWeeks(week).plusDays(3);
                assertEquals(expected, schedule.getWorkMode(date), "Week offset " + week);
            }
        }

        @ParameterizedTest(name = "T14 52x52: week offset {0} is {1}")
        @CsvSource({
                "0, ON_SITE",
                "51, ON_SITE",
                "52, REMOTE",
                "103, REMOTE",
                "104, ON_SITE",
                "-1, REMOTE",
                "-52, REMOTE",
                "-53, ON_SITE",
                "-104, ON_SITE"
        })
        void fiftyTwoByFiftyTwoBoundaries(int weekOffset, WorkMode expected) {
            WorkSchedule schedule = new WorkSchedule(REFERENCE, 52, 52);
            assertEquals(expected, schedule.getWorkMode(REFERENCE.plusWeeks(weekOffset).plusDays(1)));
        }

        @Test
        @DisplayName("T14 limit values 1 and 52 are accepted")
        void acceptsLimitValues() {
            assertAll(
                    () -> assertDoesNotThrow(() -> new WorkSchedule(REFERENCE, 1, 1)),
                    () -> assertDoesNotThrow(() -> new WorkSchedule(REFERENCE, 52, 52)),
                    () -> assertDoesNotThrow(() -> new WorkSchedule(REFERENCE, 1, 52)),
                    () -> assertDoesNotThrow(() -> new WorkSchedule(REFERENCE, 52, 1)));
        }

        @ParameterizedTest(name = "T15 {0} remote x {1} on-site repeats every full cycle")
        @CsvSource({"3, 1", "2, 2", "1, 1", "52, 52", "5, 3"})
        void fullCycleShiftKeepsSameMode(int remoteWeeks, int onSiteWeeks) {
            WorkSchedule schedule = new WorkSchedule(REFERENCE, remoteWeeks, onSiteWeeks);
            int cycleLength = remoteWeeks + onSiteWeeks;
            for (int day = -400; day <= 400; day++) {
                LocalDate date = REFERENCE.plusDays(day);
                WorkMode mode = schedule.getWorkMode(date);
                assertAll("Date " + date,
                        () -> assertEquals(mode, schedule.getWorkMode(date.plusWeeks(cycleLength))),
                        () -> assertEquals(mode, schedule.getWorkMode(date.minusWeeks(cycleLength))));
            }
        }

        @ParameterizedTest(name = "T16 {0} is {1} in 3x1")
        @CsvSource({
                "2036-11-30, ON_SITE",   // 520 weeks after the reference
                "2016-12-25, ON_SITE",   // 520 weeks before the reference
                "2016-12-18, REMOTE",    // 521 weeks before the reference
                "2000-01-03, REMOTE",    // 1406 weeks before: floorMod(-1406, 4) = 2
                "2099-12-31, REMOTE",    // 3811 weeks after: 3811 mod 4 = 3
                "1900-01-01, ON_SITE"    // 6624 weeks before: floorMod(-6624, 4) = 0
        })
        void classifiesDatesYearsAwayFromReference(LocalDate date, WorkMode expected) {
            assertEquals(expected, THREE_BY_ONE.getWorkMode(date));
        }

        @ParameterizedTest(name = "T16 {0} remote x {1} on-site matches week-by-week walk over 60 years")
        @CsvSource({"3, 1", "2, 2", "52, 52", "7, 4"})
        void directCalculationMatchesSequentialWalk(int remoteWeeks, int onSiteWeeks) {
            WorkSchedule schedule = new WorkSchedule(REFERENCE, remoteWeeks, onSiteWeeks);
            int cycleLength = remoteWeeks + onSiteWeeks;
            int weeksToWalk = 30 * 53;

            int position = 0;
            for (int week = 0; week <= weeksToWalk; week++) {
                assertWeek(schedule, REFERENCE.plusWeeks(week), position < onSiteWeeks);
                position = (position + 1) % cycleLength;
            }

            position = 0;
            for (int week = 0; week <= weeksToWalk; week++) {
                assertWeek(schedule, REFERENCE.minusWeeks(week), position < onSiteWeeks);
                position = position == 0 ? cycleLength - 1 : position - 1;
            }
        }

        private void assertWeek(WorkSchedule schedule, LocalDate weekStart, boolean onSite) {
            WorkMode expected = onSite ? WorkMode.ON_SITE : WorkMode.REMOTE;
            for (int day = 0; day < 7; day++) {
                LocalDate date = weekStart.plusDays(day);
                if (schedule.getWorkMode(date) != expected) {
                    assertEquals(expected, schedule.getWorkMode(date), "Unexpected mode for " + date);
                }
            }
        }

        @Test
        @DisplayName("Leap day is classified by its week")
        void classifiesLeapDayByItsWeek() {
            // Sunday 2028-02-27 is 63 weeks after the reference: 63 mod 4 = 3, a remote week.
            LocalDate leapDay = LocalDate.of(2028, 2, 29);
            assertAll(
                    () -> assertEquals(WorkMode.REMOTE, THREE_BY_ONE.getWorkMode(leapDay)),
                    () -> assertEquals(WorkMode.ON_SITE, THREE_BY_ONE.getWorkMode(LocalDate.of(2028, 3, 5))));
        }
    }

    @Nested
    @DisplayName("Week start convention and value semantics")
    class WeekStartAndValueSemantics {

        @ParameterizedTest(name = "Week of {0} starts on {1}")
        @CsvSource({
                "2026-12-13, 2026-12-13",
                "2026-12-14, 2026-12-13",
                "2026-12-19, 2026-12-13",
                "2026-12-20, 2026-12-20",
                "2027-01-02, 2026-12-27",
                "2028-03-01, 2028-02-27"
        })
        void weekStartIsPreviousOrSameSunday(LocalDate date, LocalDate expectedWeekStart) {
            assertEquals(expectedWeekStart, WorkSchedule.weekStartOf(date));
        }

        @Test
        void exposesConfiguredValues() {
            assertAll(
                    () -> assertEquals(ScheduleType.WEEKLY, THREE_BY_ONE.getType()),
                    () -> assertEquals(REFERENCE, THREE_BY_ONE.getReferenceWeekStart()),
                    () -> assertEquals(3, THREE_BY_ONE.getRemoteWeeks()),
                    () -> assertEquals(1, THREE_BY_ONE.getOnSiteWeeks()));
        }

        @Test
        @DisplayName("A weekly cycle has no on-site day")
        void weeklyCycleHasNoOnSiteDay() {
            assertAll(
                    () -> assertThrows(IllegalStateException.class, THREE_BY_ONE::getOnSiteDay),
                    () -> assertThrows(IllegalStateException.class, THREE_BY_ONE::getReferenceOnSiteDate));
        }

        @Test
        void equalSchedulesHaveSameParameters() {
            assertAll(
                    () -> assertEquals(new WorkSchedule(REFERENCE, 3, 1), THREE_BY_ONE),
                    () -> assertEquals(new WorkSchedule(REFERENCE, 3, 1).hashCode(), THREE_BY_ONE.hashCode()),
                    () -> assertNotEquals(TWO_BY_TWO, THREE_BY_ONE),
                    () -> assertNotEquals(new WorkSchedule(REFERENCE.plusWeeks(1), 3, 1), THREE_BY_ONE));
        }
    }

    @Nested
    @DisplayName("One on-site day every four weeks")
    class SingleDayEveryFourWeeks {

        /** Worked example of the specification: the week of Sunday, November 29, 2026, and Wednesday. */
        private static final LocalDate EXAMPLE_REFERENCE = LocalDate.of(2026, 11, 29);
        private static final WorkSchedule WEDNESDAY = WorkSchedule.singleDayEveryFourWeeks(
                EXAMPLE_REFERENCE, DayOfWeek.WEDNESDAY);

        @ParameterizedTest(name = "Worked example: week of {0} has its on-site day on {1}")
        @CsvSource({
                "2026-11-29, 2026-12-02",
                "2026-12-06, ",
                "2026-12-13, ",
                "2026-12-20, ",
                "2026-12-27, 2026-12-30"
        })
        void matchesWorkedExample(LocalDate weekStart, LocalDate onSiteDate) {
            for (int day = 1; day <= 5; day++) {
                LocalDate date = weekStart.plusDays(day);
                WorkMode expected = date.equals(onSiteDate) ? WorkMode.ON_SITE : WorkMode.REMOTE;
                assertEquals(expected, WEDNESDAY.getWorkMode(date), () -> "Unexpected mode for " + date);
            }
        }

        @ParameterizedTest(name = "{0} is ON_SITE, 28 days from the previous one")
        @ValueSource(strings = {"2026-11-04", "2026-12-02", "2026-12-30", "2027-01-27", "2027-02-24"})
        void onSiteDatesAreTwentyEightDaysApart(LocalDate date) {
            assertAll(
                    () -> assertEquals(WorkMode.ON_SITE, WEDNESDAY.getWorkMode(date)),
                    () -> assertEquals(WorkMode.ON_SITE, WEDNESDAY.getWorkMode(date.plusDays(28))),
                    () -> assertEquals(WorkMode.ON_SITE, WEDNESDAY.getWorkMode(date.minusDays(28))),
                    () -> assertEquals(WorkMode.REMOTE, WEDNESDAY.getWorkMode(date.plusWeeks(1))),
                    () -> assertEquals(WorkMode.REMOTE, WEDNESDAY.getWorkMode(date.minusWeeks(1))));
        }

        @Test
        @DisplayName("December 2026 holds two on-site dates by design: the cycle does not follow calendar months")
        void monthMayHoldTwoOnSiteDates() {
            LocalDate first = LocalDate.of(2026, 12, 1);
            long onSiteDates = first.datesUntil(first.plusMonths(1))
                    .filter(date -> WEDNESDAY.getWorkMode(date) == WorkMode.ON_SITE).count();
            assertEquals(2, onSiteDates);
        }

        @ParameterizedTest(name = "{0}: 1 on-site and 19 remote working days in every 28-day cycle")
        @EnumSource(value = DayOfWeek.class, names = {"MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY"})
        void everyWorkingDayCanBeChosen(DayOfWeek onSiteDay) {
            WorkSchedule schedule = WorkSchedule.singleDayEveryFourWeeks(EXAMPLE_REFERENCE, onSiteDay);
            for (int cycle = -5; cycle <= 5; cycle++) {
                LocalDate cycleStart = EXAMPLE_REFERENCE.plusWeeks(4L * cycle);
                for (int week = 0; week < 4; week++) {
                    LocalDate weekStart = cycleStart.plusWeeks(week);
                    int onSite = 0;
                    int remote = 0;
                    for (int day = 1; day <= 5; day++) {
                        LocalDate date = weekStart.plusDays(day);
                        if (schedule.getWorkMode(date) == WorkMode.ON_SITE) {
                            onSite++;
                            assertEquals(onSiteDay, date.getDayOfWeek(), date::toString);
                        } else {
                            remote++;
                        }
                    }
                    String context = onSiteDay + ", week of " + weekStart;
                    assertEquals(week == 0 ? 1 : 0, onSite, context);
                    assertEquals(week == 0 ? 4 : 5, remote, context);
                }
            }
        }

        @ParameterizedTest(name = "Week offset {0} is a recurrence week: {1}")
        @CsvSource({
                "-4, true", "-3, false", "-2, false", "-1, false", "0, true",
                "1, false", "2, false", "3, false", "4, true", "5, false"
        })
        void classifiesWeeksAroundTheReference(int weekOffset, boolean recurrenceWeek) {
            LocalDate wednesday = EXAMPLE_REFERENCE.plusWeeks(weekOffset).plusDays(3);
            assertAll(
                    () -> assertEquals(recurrenceWeek ? WorkMode.ON_SITE : WorkMode.REMOTE,
                            WEDNESDAY.getWorkMode(wednesday)),
                    () -> assertEquals(WorkMode.REMOTE, WEDNESDAY.getWorkMode(wednesday.minusDays(1))),
                    () -> assertEquals(WorkMode.REMOTE, WEDNESDAY.getWorkMode(wednesday.plusDays(1))));
        }

        @Test
        @DisplayName("Weekends are REMOTE in the domain; the calendar shows them neutral")
        void weekendsAreRemote() {
            assertAll(
                    () -> assertEquals(WorkMode.REMOTE, WEDNESDAY.getWorkMode(EXAMPLE_REFERENCE)),
                    () -> assertEquals(WorkMode.REMOTE, WEDNESDAY.getWorkMode(LocalDate.of(2026, 12, 5))),
                    () -> assertEquals(WorkMode.REMOTE, WEDNESDAY.getWorkMode(LocalDate.of(2026, 12, 6))));
        }

        @Test
        @DisplayName("A Friday schedule keeps its week across the Saturday to Sunday transition")
        void saturdayToSundayTransition() {
            WorkSchedule friday = WorkSchedule.singleDayEveryFourWeeks(EXAMPLE_REFERENCE, DayOfWeek.FRIDAY);
            assertAll(
                    () -> assertEquals(WorkMode.ON_SITE, friday.getWorkMode(LocalDate.of(2026, 12, 4))),
                    () -> assertEquals(WorkMode.REMOTE, friday.getWorkMode(LocalDate.of(2026, 12, 11))),
                    () -> assertEquals(WorkMode.ON_SITE, friday.getWorkMode(LocalDate.of(2027, 1, 1))),
                    () -> assertEquals(WorkMode.ON_SITE, friday.getWorkMode(LocalDate.of(2026, 11, 6))));
        }

        @Test
        @DisplayName("Leap day: Thursday 2024-02-29 from Sunday 2024-02-25, then Thursday 2024-03-28")
        void leapDay() {
            WorkSchedule thursday = WorkSchedule.singleDayEveryFourWeeks(LocalDate.of(2024, 2, 25), DayOfWeek.THURSDAY);
            assertAll(
                    () -> assertEquals(WorkMode.ON_SITE, thursday.getWorkMode(LocalDate.of(2024, 2, 29))),
                    () -> assertEquals(WorkMode.ON_SITE, thursday.getWorkMode(LocalDate.of(2024, 3, 28))),
                    () -> assertEquals(WorkMode.ON_SITE, thursday.getWorkMode(LocalDate.of(2024, 2, 1))),
                    () -> assertEquals(WorkMode.REMOTE, thursday.getWorkMode(LocalDate.of(2024, 3, 21))),
                    () -> assertEquals(WorkMode.REMOTE, thursday.getWorkMode(LocalDate.of(2024, 3, 1))));
        }

        @ParameterizedTest(name = "{0} is {1}")
        @CsvSource({
                "2036-11-19, ON_SITE",   // 520 weeks after the reference week, on its Wednesday
                "2036-11-26, REMOTE",    // 521 weeks after
                "2016-12-14, ON_SITE",   // 520 weeks before
                "2016-12-07, REMOTE",    // 521 weeks before: floorMod(-521, 4) = 3
                "1900-01-17, ON_SITE",   // 6620 weeks before: floorMod(-6620, 4) = 0
                "1900-01-24, REMOTE",    // 6619 weeks before: floorMod(-6619, 4) = 1
                "2099-12-23, ON_SITE",   // 3812 weeks after: 3812 mod 4 = 0
                "2099-12-30, REMOTE"     // 3813 weeks after: 3813 mod 4 = 1
        })
        void classifiesDatesYearsAwayFromReference(LocalDate date, WorkMode expected) {
            assertEquals(expected, WEDNESDAY.getWorkMode(date));
        }

        @Test
        @DisplayName("The classification repeats every 28 days in both directions")
        void repeatsEveryTwentyEightDays() {
            for (int day = -400; day <= 400; day++) {
                LocalDate date = EXAMPLE_REFERENCE.plusDays(day);
                WorkMode mode = WEDNESDAY.getWorkMode(date);
                assertAll("Date " + date,
                        () -> assertEquals(mode, WEDNESDAY.getWorkMode(date.plusDays(28))),
                        () -> assertEquals(mode, WEDNESDAY.getWorkMode(date.minusDays(28))));
            }
        }

        @Test
        @DisplayName("The direct calculation matches a day-by-day walk over 60 years")
        void directCalculationMatchesSequentialWalk() {
            LocalDate firstOnSite = LocalDate.of(2026, 12, 2);
            int days = 30 * 366;
            for (int day = -days; day <= days; day++) {
                LocalDate date = firstOnSite.plusDays(day);
                WorkMode expected = Math.floorMod(day, 28) == 0 ? WorkMode.ON_SITE : WorkMode.REMOTE;
                if (WEDNESDAY.getWorkMode(date) != expected) {
                    assertEquals(expected, WEDNESDAY.getWorkMode(date), "Unexpected mode for " + date);
                }
            }
        }

        @Test
        @DisplayName("Exposes its type, reference and day, and has no week counts")
        void exposesConfiguredValues() {
            assertAll(
                    () -> assertEquals(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS, WEDNESDAY.getType()),
                    () -> assertEquals(EXAMPLE_REFERENCE, WEDNESDAY.getReferenceWeekStart()),
                    () -> assertEquals(DayOfWeek.WEDNESDAY, WEDNESDAY.getOnSiteDay()),
                    () -> assertEquals(LocalDate.of(2026, 12, 2), WEDNESDAY.getReferenceOnSiteDate()),
                    () -> assertThrows(IllegalStateException.class, WEDNESDAY::getRemoteWeeks),
                    () -> assertThrows(IllegalStateException.class, WEDNESDAY::getOnSiteWeeks));
        }

        @Test
        @DisplayName("Equality distinguishes the type, the reference and the weekday")
        void valueSemantics() {
            WorkSchedule same = WorkSchedule.singleDayEveryFourWeeks(EXAMPLE_REFERENCE, DayOfWeek.WEDNESDAY);
            assertAll(
                    () -> assertEquals(same, WEDNESDAY),
                    () -> assertEquals(same.hashCode(), WEDNESDAY.hashCode()),
                    () -> assertNotEquals(WorkSchedule.singleDayEveryFourWeeks(EXAMPLE_REFERENCE, DayOfWeek.THURSDAY),
                            WEDNESDAY),
                    () -> assertNotEquals(WorkSchedule.singleDayEveryFourWeeks(EXAMPLE_REFERENCE.plusWeeks(1),
                            DayOfWeek.WEDNESDAY), WEDNESDAY),
                    () -> assertNotEquals(new WorkSchedule(EXAMPLE_REFERENCE, 3, 1), WEDNESDAY),
                    () -> assertNotEquals(WEDNESDAY, new WorkSchedule(EXAMPLE_REFERENCE, 3, 1)),
                    () -> assertTrue(WEDNESDAY.toString().contains("SINGLE_DAY_EVERY_FOUR_WEEKS")),
                    () -> assertTrue(WEDNESDAY.toString().contains("WEDNESDAY")));
        }

        @Test
        @DisplayName("A null reference or a null day is rejected")
        void rejectsNullArguments() {
            NullPointerException day = assertThrows(NullPointerException.class,
                    () -> WorkSchedule.singleDayEveryFourWeeks(EXAMPLE_REFERENCE, null));
            assertAll(
                    () -> assertThrows(NullPointerException.class,
                            () -> WorkSchedule.singleDayEveryFourWeeks(null, DayOfWeek.MONDAY)),
                    () -> assertEquals("On-site day must not be null.", day.getMessage()),
                    () -> assertThrows(NullPointerException.class, () -> WEDNESDAY.getWorkMode(null)));
        }

        @ParameterizedTest(name = "A {0} reference is rejected")
        @EnumSource(value = DayOfWeek.class, names = "SUNDAY", mode = EnumSource.Mode.EXCLUDE)
        void rejectsNonSundayReference(DayOfWeek dayOfWeek) {
            LocalDate reference = EXAMPLE_REFERENCE.with(TemporalAdjusters.nextOrSame(dayOfWeek));
            assertThrows(IllegalArgumentException.class,
                    () -> WorkSchedule.singleDayEveryFourWeeks(reference, DayOfWeek.MONDAY));
        }

        @ParameterizedTest(name = "{0} cannot be the on-site day")
        @EnumSource(value = DayOfWeek.class, names = {"SATURDAY", "SUNDAY"})
        void rejectsWeekendDay(DayOfWeek dayOfWeek) {
            IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                    () -> WorkSchedule.singleDayEveryFourWeeks(EXAMPLE_REFERENCE, dayOfWeek));
            assertEquals("On-site day must be a working day from Monday to Friday, but was " + dayOfWeek + ".",
                    exception.getMessage());
        }
    }

    @Nested
    @DisplayName("RF-18 schedules that are not hybrid")
    class NotHybrid {

        private static final WorkSchedule ON_SITE = WorkSchedule.fullyOnSite();
        private static final WorkSchedule REMOTE = WorkSchedule.fullyRemote();

        @ParameterizedTest(name = "{0} has the only work mode")
        @ValueSource(strings = {"0001-01-01", "1999-12-31", "2024-02-29", "2026-12-13", "2027-01-16", "9999-12-31"})
        void everyDate(LocalDate date) {
            assertAll(
                    () -> assertEquals(WorkMode.ON_SITE, ON_SITE.getWorkMode(date)),
                    () -> assertEquals(WorkMode.REMOTE, REMOTE.getWorkMode(date)));
        }

        @Test
        @DisplayName("They have a type and nothing else: every other getter and a null date are refused")
        void guards() {
            for (WorkSchedule schedule : new WorkSchedule[] {ON_SITE, REMOTE}) {
                assertAll(
                        () -> assertThrows(IllegalStateException.class, schedule::getReferenceWeekStart),
                        () -> assertThrows(IllegalStateException.class, schedule::getRemoteWeeks),
                        () -> assertThrows(IllegalStateException.class, schedule::getOnSiteWeeks),
                        () -> assertThrows(IllegalStateException.class, schedule::getOnSiteDay),
                        () -> assertThrows(IllegalStateException.class, schedule::getReferenceOnSiteDate),
                        () -> assertThrows(NullPointerException.class, () -> schedule.getWorkMode(null)));
            }
            assertAll(
                    () -> assertEquals(ScheduleType.FULLY_ON_SITE, ON_SITE.getType()),
                    () -> assertEquals(ScheduleType.FULLY_REMOTE, REMOTE.getType()));
        }

        @Test
        @DisplayName("Equality, hash code and text work without a reference")
        void valueSemantics() {
            assertAll(
                    () -> assertEquals(ON_SITE, WorkSchedule.fullyOnSite()),
                    () -> assertEquals(ON_SITE.hashCode(), WorkSchedule.fullyOnSite().hashCode()),
                    () -> assertNotEquals(ON_SITE, REMOTE),
                    () -> assertNotEquals(ON_SITE, THREE_BY_ONE),
                    () -> assertNotEquals(THREE_BY_ONE, ON_SITE),
                    () -> assertEquals("WorkSchedule[type=FULLY_REMOTE]", REMOTE.toString()));
        }

        @Test
        @DisplayName("Only the first two types are hybrid cycles; the others, and no schedule, give no cycle")
        void hybrid() {
            WorkSchedule singleDay = WorkSchedule.singleDayEveryFourWeeks(REFERENCE, DayOfWeek.MONDAY);
            assertAll(
                    () -> assertEquals(List.of("WEEKLY", "SINGLE_DAY_EVERY_FOUR_WEEKS", "FULLY_ON_SITE", "FULLY_REMOTE"),
                            Arrays.stream(ScheduleType.values()).map(Enum::name).toList(), "the names are saved"),
                    () -> assertTrue(THREE_BY_ONE.isHybrid() && singleDay.isHybrid()),
                    () -> assertFalse(ON_SITE.isHybrid() || REMOTE.isHybrid()),
                    () -> assertSame(THREE_BY_ONE, WorkSchedule.hybridCycleOf(THREE_BY_ONE)),
                    () -> assertSame(singleDay, WorkSchedule.hybridCycleOf(singleDay)),
                    () -> assertNull(WorkSchedule.hybridCycleOf(ON_SITE)),
                    () -> assertNull(WorkSchedule.hybridCycleOf(REMOTE)),
                    () -> assertNull(WorkSchedule.hybridCycleOf(null)));
        }
    }
}
