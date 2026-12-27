package com.github.lrsegura.hybridworkcalendar.domain;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.github.lrsegura.hybridworkcalendar.domain.VacationSearch.RangeProblem;

/**
 * VP-14: the candidates of a search and their order. The expected orders are worked out by hand
 * from the calendar of January and February 2027, or compared with a separate calculation.
 */
class VacationSearchTest {

    private static final LocalDate JANUARY_1 = LocalDate.of(2027, 1, 1);
    private static final LocalDate JANUARY_31 = LocalDate.of(2027, 1, 31);
    /** On-site from January 18 to 22, and from December 21 to 25, before the vacations. */
    private static final WorkSchedule WEEKLY_3X1 = new WorkSchedule(LocalDate.of(2026, 12, 20), 3, 1);
    private static final HolidayCalendar NO_HOLIDAYS = HolidayCalendar.empty();

    private static List<LocalDate> starts(List<VacationResult> results) {
        return results.stream().map(VacationResult::start).toList();
    }

    private static LocalDate january(int day) {
        return LocalDate.of(2027, 1, day);
    }

    private static HolidayCalendar holidays(LocalDate... dates) {
        return HolidayCalendar.of(List.of(dates).stream().map(date -> new Holiday(date, "")).toList());
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(VacationObjective.class)
    @DisplayName("Every working day of the range is tried once, both ends included, and equals the manual calculation")
    void candidates(VacationObjective objective) {
        HolidayCalendar holidays = holidays(january(1), january(20), january(31));
        List<VacationResult> results = new VacationSearch(JANUARY_1, JANUARY_31, 10, objective).run(holidays, WEEKLY_3X1, Horizons.EVERYTHING);
        Set<LocalDate> expected = new HashSet<>();
        for (int day = 1; day <= 31; day++) {
            LocalDate date = january(day);
            if (date.getDayOfWeek() != DayOfWeek.SATURDAY && date.getDayOfWeek() != DayOfWeek.SUNDAY
                    && day != 1 && day != 20) {
                expected.add(date);
            }
        }
        assertAll(
                () -> assertEquals(expected.size(), results.size()),
                () -> assertEquals(expected, new HashSet<>(starts(results))),
                () -> assertTrue(results.stream().anyMatch(result -> result.end().isAfter(JANUARY_31)),
                        "a vacation may end after the range"),
                () -> results.forEach(result -> assertEquals(VacationCalculator.calculate(
                        new VacationRequest(result.start(), 10), holidays, WEEKLY_3X1, Horizons.EVERYTHING), result)));
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(VacationObjective.class)
    @DisplayName("RF-22: a company day off is no start, and gives the same dates and order as a holiday would")
    void companyDays(VacationObjective objective) {
        HolidayCalendar company = HolidayCalendar.of(List.of(new CompanyDayOff(january(20), "")));
        VacationSearch search = new VacationSearch(JANUARY_1, JANUARY_31, 5, objective);
        List<VacationResult> results = search.run(company, WEEKLY_3X1, Horizons.EVERYTHING);
        assertAll(
                () -> assertFalse(starts(results).contains(january(20))),
                () -> assertEquals(20, results.size()),
                () -> results.forEach(result -> assertEquals(VacationCalculator.calculate(result.request(), company, WEEKLY_3X1, Horizons.EVERYTHING), result)),
                () -> assertTrue(objective == VacationObjective.WEEKDAY_HOLIDAYS
                        || starts(search.run(holidays(january(20)), WEEKLY_3X1, Horizons.EVERYTHING)).getFirst().equals(starts(results).getFirst())));
    }

    @Test
    @DisplayName("Days off first: five days from Monday January 4 to 8 rest nine days, and the on-site week wins the tie")
    void byDaysOff() {
        List<VacationResult> results = new VacationSearch(january(4), january(29), 5,
                VacationObjective.CONTINUOUS_DAYS_OFF).run(NO_HOLIDAYS, WEEKLY_3X1, Horizons.EVERYTHING);
        // Only a Monday start gives nine days; the others give seven. Then on-site days, then the date:
        // from the 19th to the 22nd four, three, two and one, and in the week before one to four.
        assertEquals(List.of(january(18), january(4), january(11), january(25), january(15), january(19),
                january(14), january(20)), starts(results).subList(0, 8));
        assertEquals(List.of(9, 9, 9, 9, 7), results.stream().limit(5).map(VacationResult::continuousDaysOff).toList());
    }

    @Test
    @DisplayName("Holidays first, then days off, then on-site days, then the earliest start")
    void byHolidays() {
        // Thursday January 14: a vacation of three days that contains it lasts one day more.
        List<VacationResult> results = new VacationSearch(january(11), january(29), 3,
                VacationObjective.WEEKDAY_HOLIDAYS).run(holidays(january(14)), WEEKLY_3X1, Horizons.EVERYTHING);
        // The 12th (12, 13, 15) and the 13th (13, 15, 18) contain it; the 12th rests until Sunday
        // the 17th, six days, as the 13th does until Monday the 18th, which also avoids an on-site day.
        assertEquals(List.of(january(13), january(12)), starts(results).subList(0, 2));
        assertTrue(results.stream().skip(2).allMatch(result -> result.weekdayHolidays() == 0));
    }

    @Test
    @DisplayName("On-site days first: the on-site week, and a holiday in it is not an avoided day")
    void byOnSiteDays() {
        VacationSearch search = new VacationSearch(january(11), january(22), 5, VacationObjective.ON_SITE_DAYS);
        assertAll(
                () -> assertEquals(january(18), search.run(NO_HOLIDAYS, WEEKLY_3X1, Horizons.EVERYTHING).getFirst().start()),
                // With the 20th off, no start avoids more than four; the 15th ends on Friday the 22nd, and
                // so rests longer (15 to 24) than the 18th, which ends on Monday the 25th (16 to 25).
                () -> assertEquals(4, onSite(search.run(holidays(january(20)), WEEKLY_3X1, Horizons.EVERYTHING).getFirst())),
                () -> assertEquals(january(15), search.run(holidays(january(20)), WEEKLY_3X1, Horizons.EVERYTHING).getFirst().start()));
    }

    private static int onSite(VacationResult result) {
        return result.workModeDays().orElseThrow().onSite();
    }

    @Test
    @DisplayName("Single-day schedule: only starts whose days reach Wednesday January 20 avoid an on-site day")
    void singleDaySchedule() {
        WorkSchedule wednesday = WorkSchedule.singleDayEveryFourWeeks(LocalDate.of(2027, 1, 17), DayOfWeek.WEDNESDAY);
        List<VacationResult> results = new VacationSearch(january(11), january(29), 2, VacationObjective.ON_SITE_DAYS)
                .run(NO_HOLIDAYS, wednesday, Horizons.EVERYTHING);
        assertAll(
                () -> assertEquals(Set.of(january(19), january(20)), new HashSet<>(starts(results).subList(0, 2))),
                () -> assertEquals(1, onSite(results.get(1))),
                () -> assertEquals(0, onSite(results.get(2))));
    }

    @Test
    @DisplayName("Without a schedule on-site days cannot be searched, and decide no tie in the other objectives")
    void withoutSchedule() {
        assertThrows(IllegalArgumentException.class, () -> new VacationSearch(JANUARY_1, JANUARY_31, 5,
                VacationObjective.ON_SITE_DAYS).run(NO_HOLIDAYS, null, Horizons.EVERYTHING));
        assertEquals(List.of(january(4), january(11), january(18), january(25), january(1)),
                starts(new VacationSearch(JANUARY_1, JANUARY_31, 5, VacationObjective.CONTINUOUS_DAYS_OFF)
                        .run(NO_HOLIDAYS, null, Horizons.EVERYTHING)).subList(0, 5));
    }

    @Test
    @DisplayName("One day, a weekend, and the end of the supported years")
    void edges() {
        VacationObjective objective = VacationObjective.CONTINUOUS_DAYS_OFF;
        LocalDate last = LocalDate.of(9999, 12, 31);
        assertAll(
                () -> assertEquals(List.of(january(18)),
                        starts(new VacationSearch(january(18), january(18), 5, objective).run(NO_HOLIDAYS, null, Horizons.EVERYTHING))),
                () -> assertEquals(List.of(),
                        new VacationSearch(january(16), january(17), 5, objective).run(NO_HOLIDAYS, null, Horizons.EVERYTHING)),
                // Friday December 31, 9999 has no next working day, and the 30th returns on it.
                () -> assertEquals(List.of(last.minusDays(1)),
                        starts(new VacationSearch(last.minusDays(1), last, 1, objective).run(NO_HOLIDAYS, null, Horizons.EVERYTHING))));
    }

    @Test
    @DisplayName("Ranges: 366 days at most, in order, within the years 0001 to 9999")
    void ranges() {
        assertAll(
                () -> assertEquals(Optional.empty(), VacationSearch.rangeProblem(LocalDate.of(2028, 1, 1), LocalDate.of(2028, 12, 31))),
                () -> assertEquals(Optional.of(RangeProblem.TOO_LONG), VacationSearch.rangeProblem(JANUARY_1, LocalDate.of(2028, 1, 2))),
                () -> assertEquals(Optional.of(RangeProblem.REVERSED), VacationSearch.rangeProblem(JANUARY_31, JANUARY_1)),
                () -> assertEquals(Optional.of(RangeProblem.UNSUPPORTED_DATE),
                        VacationSearch.rangeProblem(LocalDate.of(0, 12, 31), LocalDate.of(1, 1, 5))),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new VacationSearch(JANUARY_31, JANUARY_1, 5, VacationObjective.WEEKDAY_HOLIDAYS)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new VacationSearch(JANUARY_1, JANUARY_31, 0, VacationObjective.WEEKDAY_HOLIDAYS)));
    }

    @Test
    @DisplayName("RF-18 a schedule that is not hybrid orders as none does, and refuses the objective of on-site days")
    void notHybrid() {
        HolidayCalendar holidays = holidays(january(14), january(20));
        for (WorkSchedule schedule : List.of(WorkSchedule.fullyOnSite(), WorkSchedule.fullyRemote())) {
            assertThrows(IllegalArgumentException.class, () -> new VacationSearch(JANUARY_1, JANUARY_31, 5,
                    VacationObjective.ON_SITE_DAYS).run(holidays, schedule, Horizons.EVERYTHING));
            for (VacationObjective objective : List.of(VacationObjective.CONTINUOUS_DAYS_OFF,
                    VacationObjective.WEEKDAY_HOLIDAYS)) {
                VacationSearch search = new VacationSearch(JANUARY_1, JANUARY_31, 5, objective);
                assertEquals(search.run(holidays, null, Horizons.EVERYTHING), search.run(holidays, schedule, Horizons.EVERYTHING));
            }
        }
    }
}
