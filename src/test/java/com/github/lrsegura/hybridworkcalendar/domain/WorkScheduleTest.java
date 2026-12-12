package com.github.lrsegura.hybridworkcalendar.domain;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;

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
                    () -> assertEquals(REFERENCE, THREE_BY_ONE.getReferenceWeekStart()),
                    () -> assertEquals(3, THREE_BY_ONE.getRemoteWeeks()),
                    () -> assertEquals(1, THREE_BY_ONE.getOnSiteWeeks()));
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
}
