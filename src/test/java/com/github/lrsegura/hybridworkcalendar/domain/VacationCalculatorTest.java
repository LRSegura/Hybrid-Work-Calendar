package com.github.lrsegura.hybridworkcalendar.domain;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.github.lrsegura.hybridworkcalendar.domain.VacationOutcome.Problem;
import com.github.lrsegura.hybridworkcalendar.domain.VacationResult.WorkModeDays;

/** RF-17, VP-02 to VP-04: vacation dates and statistics, against explicit expected values. */
class VacationCalculatorTest {

    /** 3x1, on-site in the weeks of January 17 and February 14, 2027, and every four weeks. */
    private static final WorkSchedule WEEKLY_3X1 = new WorkSchedule(LocalDate.of(2027, 1, 17), 3, 1);

    private static HolidayCalendar holidays(String... dates) {
        return HolidayCalendar.of(Arrays.stream(dates).map(date -> new Holiday(LocalDate.parse(date), "")).toList());
    }

    private static VacationResult result(String start, int days, HolidayCalendar holidays, WorkSchedule schedule) {
        return assertInstanceOf(VacationResult.class,
                VacationCalculator.calculate(new VacationRequest(LocalDate.parse(start), days), holidays, schedule, Horizons.EVERYTHING));
    }

    private static Problem problem(LocalDate start, int days, HolidayCalendar holidays) {
        return assertInstanceOf(VacationOutcome.Invalid.class,
                VacationCalculator.calculate(new VacationRequest(start, days), holidays, null, Horizons.EVERYTHING)).problem();
    }

    @ParameterizedTest(name = "{0}, {1} days, holiday {2}")
    @CsvSource({
            "2027-01-11,10,,2027-01-22,2027-01-25,12,16,0",
            "2027-01-11,10,2027-01-21,2027-01-25,2027-01-26,15,17,1",
            "2027-01-11,10,2027-01-17,2027-01-22,2027-01-25,12,16,0",
            "2027-01-15,1,,2027-01-15,2027-01-18,1,3,0",
            "2026-12-30,3,2027-01-01,2027-01-04,2027-01-05,6,6,1",
            // Leap day: Monday to Thursday, with and without February 29 (a Tuesday).
            "2028-02-28,4,,2028-03-02,2028-03-03,4,6,0",
            "2028-02-28,4,2028-02-29,2028-03-03,2028-03-06,5,9,1"})
    @DisplayName("VP-03 worked examples of the plan, year change and leap day")
    void workedExamples(String start, int days, String holiday, LocalDate end, LocalDate returnToWork, int calendarDays,
            int daysOff, int weekdayHolidays) {
        VacationResult result = result(start, days, holiday == null ? holidays() : holidays(holiday), null);
        assertAll(
                () -> assertEquals(end, result.end()),
                () -> assertEquals(returnToWork, result.returnToWork()),
                () -> assertEquals(calendarDays, result.calendarDays()),
                () -> assertEquals(daysOff, result.continuousDaysOff()),
                () -> assertEquals(weekdayHolidays, result.weekdayHolidays()),
                () -> assertEquals(days, result.chargedDates().size()),
                () -> assertEquals(days, new TreeSet<>(result.chargedDates()).size(), "each date once"),
                () -> assertEquals(LocalDate.parse(start), result.chargedDates().getFirst()),
                () -> assertEquals(end, result.chargedDates().getLast()),
                () -> assertEquals(Optional.empty(), result.workModeDays()));
    }

    @ParameterizedTest(name = "{0} days, holiday {1}, company {2}")
    @CsvSource(delimiter = '|', nullValues = "-", value = {
            "3 | 2027-12-25 | 2027-12-23 2027-12-24 | 2027-12-22 | 2027-12-27 | 9 | 2027-12-18 | 2027-12-26 | 0 | 0",
            "5 | -          | 2027-12-23 2027-12-24 | 2027-12-28 | 2027-12-29 | 11 | 2027-12-18 | 2027-12-28 | 0 | 2",
            "5 | 2027-12-22 | 2027-12-22            | 2027-12-27 | 2027-12-28 | 10 | 2027-12-18 | 2027-12-27 | 1 | 0",
            // On a Saturday it changes nothing and is not counted.
            "5 | -          | 2027-12-25            | 2027-12-24 | 2027-12-27 | 9 | 2027-12-18 | 2027-12-26 | 0 | 0"})
    @DisplayName("RF-22 worked examples from Monday December 20, 2027: company days off are skipped like holidays, and counted apart")
    void companyDays(int days, String holiday, String company, LocalDate end, LocalDate returnToWork, int daysOff,
            LocalDate restStart, LocalDate restEnd, int weekdayHolidays, int weekdayCompanyDays) {
        List<RegisteredDay> registered = new ArrayList<>();
        Arrays.stream(company.split(" ")).forEach(date -> registered.add(new CompanyDayOff(LocalDate.parse(date), "")));
        if (holiday != null) {
            registered.add(new Holiday(LocalDate.parse(holiday), ""));
        }
        VacationResult result = result("2027-12-20", days, HolidayCalendar.of(registered), WEEKLY_3X1);
        assertAll(
                () -> assertEquals(end, result.end()),
                () -> assertEquals(returnToWork, result.returnToWork()),
                () -> assertEquals(daysOff, result.continuousDaysOff()),
                () -> assertEquals(restStart, result.restStart()),
                () -> assertEquals(restEnd, result.restEnd()),
                () -> assertEquals(days, result.chargedDates().size()),
                () -> assertEquals(weekdayHolidays, result.weekdayHolidays()),
                () -> assertEquals(weekdayCompanyDays, result.weekdayCompanyDays()),
                () -> assertEquals(days, result.workModeDays().orElseThrow().onSite() + result.workModeDays().orElseThrow().remote()));
    }

    @Test
    @DisplayName("RF-22 a start on a company day off is refused by its own reason; the holiday goes first on both")
    void startOnCompanyDay() {
        LocalDate date = LocalDate.of(2027, 12, 24);
        assertAll(
                () -> assertEquals(Problem.START_ON_COMPANY_DAY, problem(date, 1, HolidayCalendar.of(List.of(new CompanyDayOff(date, ""))))),
                () -> assertEquals(Problem.START_ON_HOLIDAY, problem(date, 1,
                        HolidayCalendar.of(List.of(new CompanyDayOff(date, ""), new Holiday(date, ""))))));
    }

    @Test
    @DisplayName("VP-03 consecutive holidays next to the vacation lengthen the rest but are not in the vacation")
    void adjacentHolidays() {
        // Holidays on Thursday 7 and Friday 8 before, and Monday 18 and Tuesday 19 after.
        VacationResult result = result("2027-01-11", 5,
                holidays("2027-01-07", "2027-01-08", "2027-01-18", "2027-01-19"), new WorkSchedule(LocalDate.of(2026, 12, 20), 3, 1));
        assertAll(
                () -> assertEquals(LocalDate.of(2027, 1, 15), result.end()),
                () -> assertEquals(LocalDate.of(2027, 1, 20), result.returnToWork()),
                () -> assertEquals(LocalDate.of(2027, 1, 7), result.restStart()),
                () -> assertEquals(LocalDate.of(2027, 1, 19), result.restEnd()),
                () -> assertEquals(13, result.continuousDaysOff()),
                () -> assertEquals(5, result.calendarDays()),
                () -> assertEquals(0, result.weekdayHolidays()),
                () -> assertEquals(Optional.of(new WorkModeDays(0, 5)), result.workModeDays(),
                        "on-site holidays after the vacation are not on-site days it avoided"));
    }

    @Test
    @DisplayName("VP-03 only working days are charged; weekends and holidays are days off")
    void chargedDates() {
        VacationResult result = result("2027-01-20", 3, holidays("2027-01-21"), null);
        assertAll(
                () -> assertEquals(List.of(LocalDate.of(2027, 1, 20), LocalDate.of(2027, 1, 22), LocalDate.of(2027, 1, 25)),
                        result.chargedDates()),
                () -> assertFalse(result.isCharged(LocalDate.of(2027, 1, 21))),
                () -> assertTrue(result.isDayOff(LocalDate.of(2027, 1, 21))),
                () -> assertTrue(result.isDayOff(LocalDate.of(2027, 1, 23))),
                () -> assertFalse(result.isCharged(LocalDate.of(2027, 1, 23))),
                () -> assertFalse(result.isDayOff(LocalDate.of(2027, 1, 19))),
                () -> assertFalse(result.isDayOff(result.returnToWork())),
                () -> assertThrows(UnsupportedOperationException.class, () -> result.chargedDates().clear()));
    }

    @Test
    @DisplayName("VP-04 the plan's 3x1 example: 4 on-site days avoided, 6 remote, 1 holiday, 10 used")
    void weeklyStatistics() {
        VacationResult result = result("2027-01-11", 10, holidays("2027-01-21"), new WorkSchedule(LocalDate.of(2026, 12, 20), 3, 1));
        assertAll(
                () -> assertEquals(Optional.of(new WorkModeDays(4, 6)), result.workModeDays()),
                () -> assertEquals(1, result.weekdayHolidays()));
    }

    @ParameterizedTest(name = "{0} weeks from the reference")
    @ValueSource(ints = {0, 4, 520})
    @DisplayName("VP-04 four weeks of a 3x1 cycle avoid five on-site days, however far from the reference")
    void farFromReference(int weeks) {
        LocalDate monday = LocalDate.of(2027, 1, 18).plusWeeks(weeks);
        assertAll(
                () -> assertEquals(Optional.of(new WorkModeDays(5, 15)),
                        result(monday.toString(), 20, holidays(), WEEKLY_3X1).workModeDays()),
                () -> assertEquals(Optional.of(new WorkModeDays(10, 10)), result(monday.toString(), 20, holidays(),
                        new WorkSchedule(LocalDate.of(2027, 1, 17), 2, 2)).workModeDays()));
    }

    @Test
    @DisplayName("VP-04 a block of 52 on-site weeks ends exactly after 260 working days")
    void longestBlocks() {
        VacationResult result = result("2027-01-18", 366, holidays(), new WorkSchedule(LocalDate.of(2027, 1, 17), 52, 52));
        assertEquals(Optional.of(new WorkModeDays(260, 106)), result.workModeDays());
    }

    @ParameterizedTest
    @EnumSource(value = DayOfWeek.class, names = {"SATURDAY", "SUNDAY"}, mode = EnumSource.Mode.EXCLUDE)
    @DisplayName("VP-04 a single-day schedule avoids one on-site day in four weeks, none if it is a holiday")
    void singleDayStatistics(DayOfWeek day) {
        WorkSchedule schedule = WorkSchedule.singleDayEveryFourWeeks(LocalDate.of(2026, 12, 20), day);
        LocalDate onSite = LocalDate.of(2027, 1, 17).plusDays(day.getValue());
        VacationResult withHoliday = result("2027-01-11", 10, holidays(onSite.toString()), schedule);
        assertAll(
                () -> assertEquals(Optional.of(new WorkModeDays(1, 19)),
                        result("2027-01-11", 20, holidays(), schedule).workModeDays()),
                () -> assertEquals(Optional.of(new WorkModeDays(0, 10)), withHoliday.workModeDays()),
                () -> assertEquals(1, withHoliday.weekdayHolidays()));
    }

    @Test
    @DisplayName("VP-02 weekend and holiday starts are refused, never moved")
    void invalidStarts() {
        LocalDate saturday = LocalDate.of(2027, 1, 16);
        LocalDate monday = LocalDate.of(2027, 1, 18);
        assertAll(
                () -> assertEquals(Problem.START_ON_WEEKEND, problem(saturday, 5, holidays())),
                () -> assertEquals(Problem.START_ON_WEEKEND, problem(saturday.plusDays(1), 5, holidays("2027-01-17"))),
                () -> assertEquals(Problem.START_ON_HOLIDAY, problem(monday, 5, holidays("2027-01-18"))));
    }

    @ParameterizedTest
    @ValueSource(ints = {Integer.MIN_VALUE, -1, 0, 367, Integer.MAX_VALUE})
    @DisplayName("VP-02 counts outside 1 to 366 are refused before any calculation")
    void invalidCounts(int days) {
        assertThrows(IllegalArgumentException.class, () -> new VacationRequest(LocalDate.of(2027, 1, 18), days));
    }

    @Test
    @DisplayName("VP-02 a missing or unsupported start is refused")
    void invalidRequestDates() {
        assertAll(
                () -> assertThrows(NullPointerException.class, () -> new VacationRequest(null, 1)),
                () -> assertThrows(IllegalArgumentException.class, () -> new VacationRequest(LocalDate.of(10000, 1, 3), 1)),
                () -> assertThrows(IllegalArgumentException.class, () -> new VacationRequest(LocalDate.of(0, 12, 29), 1)));
    }

    @Test
    @DisplayName("VP-02 20 and 366 days have an exact end")
    void longCounts() {
        assertAll(
                () -> assertEquals(LocalDate.of(2027, 2, 12), result("2027-01-18", 20, holidays(), null).end()),
                // 366 = 73 weeks of 5 days and 1 more, a Monday.
                () -> assertEquals(LocalDate.of(2027, 1, 18).plusWeeks(73),
                        result("2027-01-18", 366, holidays(), null).end()));
    }

    @Test
    @DisplayName("VP-02 results that would leave the years 0001 to 9999 are refused, without overflow")
    void supportedYears() {
        // December 31, 9999 is a Friday and January 1, 0001 a Monday, so both have days off beyond.
        assertAll(
                () -> assertEquals(Problem.OUTSIDE_SUPPORTED_DATES, problem(LocalDate.of(9999, 12, 31), 1, holidays())),
                () -> assertEquals(Problem.OUTSIDE_SUPPORTED_DATES, problem(LocalDate.of(9999, 12, 30), 366, holidays())),
                () -> assertEquals(LocalDate.of(9999, 12, 31), result("9999-12-30", 1, holidays(), null).returnToWork()),
                () -> assertEquals(Problem.OUTSIDE_SUPPORTED_DATES,
                        problem(LocalDate.of(9999, 12, 30), 1, holidays("9999-12-31"))),
                () -> assertEquals(Problem.OUTSIDE_SUPPORTED_DATES, problem(LocalDate.of(1, 1, 1), 1, holidays())),
                () -> assertEquals(LocalDate.of(1, 1, 2), result("0001-01-02", 1, holidays(), null).restStart()));
    }

    @Test
    @DisplayName("RF-18 without a hybrid cycle the dates are the same, and there are no measures by work mode")
    void notHybrid() {
        VacationResult weekly = result("2027-01-11", 10, holidays("2027-01-21"), new WorkSchedule(LocalDate.of(2026, 12, 20), 3, 1));
        for (WorkSchedule schedule : new WorkSchedule[] {WorkSchedule.fullyOnSite(), WorkSchedule.fullyRemote()}) {
            VacationResult result = result("2027-01-11", 10, holidays("2027-01-21"), schedule);
            assertAll(
                    () -> assertEquals(LocalDate.of(2027, 1, 25), result.end()),
                    () -> assertEquals(LocalDate.of(2027, 1, 26), result.returnToWork()),
                    () -> assertEquals(15, result.calendarDays()),
                    () -> assertEquals(17, result.continuousDaysOff()),
                    () -> assertEquals(1, result.weekdayHolidays()),
                    () -> assertEquals(weekly.chargedDates(), result.chargedDates()),
                    () -> assertEquals(Optional.empty(), result.workModeDays()),
                    () -> assertEquals(result("2027-01-11", 10, holidays("2027-01-21"), null), result));
        }
    }
}
