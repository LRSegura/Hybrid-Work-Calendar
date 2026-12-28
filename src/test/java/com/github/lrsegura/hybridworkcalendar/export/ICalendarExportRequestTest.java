package com.github.lrsegura.hybridworkcalendar.export;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.Year;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import com.github.lrsegura.hybridworkcalendar.domain.Horizons;
import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;

/**
 * The workdays of an iCalendar export (RF-15): the dates of exactly the month or year chosen,
 * weekends left out, each date once with its work mode, filtered. Expected work modes are computed
 * here on their own, from the week arithmetic of the specification, or written out by hand for the
 * worked examples, rather than taken from the exporter.
 */
class ICalendarExportRequestTest {

    private static final LocalDate SUNDAY_JANUARY_3_2027 = LocalDate.of(2027, 1, 3);
    private static final LocalDate SUNDAY_NOVEMBER_29_2026 = LocalDate.of(2026, 11, 29);
    private static final WorkSchedule WEEKLY_3X1 = new WorkSchedule(SUNDAY_JANUARY_3_2027, 3, 1);
    private static final WorkSchedule WEDNESDAYS =
            WorkSchedule.singleDayEveryFourWeeks(SUNDAY_NOVEMBER_29_2026, DayOfWeek.WEDNESDAY);

    private static ICalendarExportRequest month(int year, int month, WorkSchedule schedule, WorkdayFilter filter) {
        return ICalendarExportRequest.of(CalendarExportRequest.forMonth(YearMonth.of(year, month), schedule, Horizons.EVERYTHING), filter);
    }

    private static ICalendarExportRequest year(int year, WorkSchedule schedule, WorkdayFilter filter) {
        return ICalendarExportRequest.of(CalendarExportRequest.forYear(Year.of(year), schedule, Horizons.EVERYTHING), filter);
    }

    private static List<LocalDate> dates(ICalendarExportRequest request) {
        return request.getWorkdays().stream().map(ICalendarExportRequest.Workday::date).toList();
    }

    private static List<LocalDate> datesOf(int year, int month, int... days) {
        return IntStream.of(days).mapToObj(day -> LocalDate.of(year, month, day)).toList();
    }

    // ---- Independent expectations ----------------------------------------------------------

    /** A weekly schedule, by its definition: the first on-site weeks of each cycle are on-site. */
    private record Weekly(LocalDate reference, int remoteWeeks, int onSiteWeeks) {

        WorkMode modeOf(LocalDate date) {
            LocalDate weekStart = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY));
            long weeks = ChronoUnit.WEEKS.between(reference, weekStart);
            return Math.floorMod(weeks, remoteWeeks + onSiteWeeks) < onSiteWeeks ? WorkMode.ON_SITE : WorkMode.REMOTE;
        }

        WorkSchedule schedule() {
            return new WorkSchedule(reference, remoteWeeks, onSiteWeeks);
        }
    }

    /** A single-day schedule, by its definition: the chosen weekday of every fourth week. */
    private static WorkMode singleDayModeOf(LocalDate reference, DayOfWeek day, LocalDate date) {
        LocalDate weekStart = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY));
        long weeks = ChronoUnit.WEEKS.between(reference, weekStart);
        return Math.floorMod(weeks, 4) == 0 && date.getDayOfWeek() == day ? WorkMode.ON_SITE : WorkMode.REMOTE;
    }

    private interface ModeRule {
        WorkMode modeOf(LocalDate date);
    }

    /** Every Monday to Friday from first, or the reference if later (RF-25), to end, exclusive, whose expected mode the filter includes. */
    private static List<ICalendarExportRequest.Workday> expected(LocalDate first, LocalDate end, LocalDate reference,
            ModeRule rule, WorkdayFilter filter) {
        List<ICalendarExportRequest.Workday> workdays = new ArrayList<>();
        for (LocalDate date = first; date.isBefore(end); date = date.plusDays(1)) {
            if (date.getDayOfWeek().getValue() >= DayOfWeek.SATURDAY.getValue() || date.isBefore(reference)) {
                continue;
            }
            WorkMode mode = rule.modeOf(date);
            boolean included = switch (filter) {
                case ON_SITE_ONLY -> mode == WorkMode.ON_SITE;
                case REMOTE_ONLY -> mode == WorkMode.REMOTE;
                case ON_SITE_AND_REMOTE -> true;
            };
            if (included) {
                workdays.add(new ICalendarExportRequest.Workday(date, mode));
            }
        }
        return workdays;
    }

    // ---- ICS-01: classification and filters -------------------------------------------------

    static Stream<Arguments> weeklyCases() {
        List<Weekly> patterns = List.of(new Weekly(SUNDAY_JANUARY_3_2027, 3, 1), new Weekly(LocalDate.of(2026, 12, 13), 2, 2),
                new Weekly(LocalDate.of(2027, 1, 10), 1, 1), new Weekly(LocalDate.of(2024, 2, 25), 5, 3),
                new Weekly(LocalDate.of(2026, 6, 7), 52, 52));
        List<Arguments> cases = new ArrayList<>();
        for (Weekly pattern : patterns) {
            for (WorkdayFilter filter : WorkdayFilter.values()) {
                for (int year : new int[] {pattern.reference().getYear() - 3, pattern.reference().getYear(),
                        pattern.reference().getYear() + 2}) {
                    cases.add(Arguments.of(pattern, filter, year));
                }
            }
        }
        return cases.stream();
    }

    @ParameterizedTest(name = "{0}, {1}, {2}")
    @MethodSource("weeklyCases")
    @DisplayName("Weekly cycles: every month and the year hold exactly the expected workdays, in order")
    void weeklyCycles(Weekly pattern, WorkdayFilter filter, int year) {
        WorkSchedule schedule = pattern.schedule();
        ICalendarExportRequest whole = year(year, schedule, filter);
        assertEquals(expected(LocalDate.of(year, 1, 1), LocalDate.of(year + 1, 1, 1), pattern.reference(), pattern::modeOf, filter),
                whole.getWorkdays());
        for (Month month : Month.values()) {
            YearMonth yearMonth = YearMonth.of(year, month);
            assertEquals(expected(yearMonth.atDay(1), yearMonth.plusMonths(1).atDay(1), pattern.reference(), pattern::modeOf, filter),
                    month(year, month.getValue(), schedule, filter).getWorkdays(), yearMonth::toString);
        }
    }

    static Stream<Arguments> singleDayCases() {
        List<Arguments> cases = new ArrayList<>();
        for (DayOfWeek day : List.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY,
                DayOfWeek.FRIDAY)) {
            for (WorkdayFilter filter : WorkdayFilter.values()) {
                for (int year : new int[] {2023, 2024, 2026, 2027, 2031}) {
                    cases.add(Arguments.of(day, filter, year));
                }
            }
        }
        return cases.stream();
    }

    @ParameterizedTest(name = "{0}, {1}, {2}")
    @MethodSource("singleDayCases")
    @DisplayName("One day every 4 weeks, on each weekday: every month and the year hold exactly the expected workdays")
    void singleDaySchedules(DayOfWeek day, WorkdayFilter filter, int year) {
        WorkSchedule schedule = WorkSchedule.singleDayEveryFourWeeks(SUNDAY_NOVEMBER_29_2026, day);
        ModeRule rule = date -> singleDayModeOf(SUNDAY_NOVEMBER_29_2026, day, date);
        assertEquals(expected(LocalDate.of(year, 1, 1), LocalDate.of(year + 1, 1, 1), SUNDAY_NOVEMBER_29_2026, rule, filter),
                year(year, schedule, filter).getWorkdays());
        for (Month month : Month.values()) {
            YearMonth yearMonth = YearMonth.of(year, month);
            assertEquals(expected(yearMonth.atDay(1), yearMonth.plusMonths(1).atDay(1), SUNDAY_NOVEMBER_29_2026, rule, filter),
                    month(year, month.getValue(), schedule, filter).getWorkdays(), yearMonth::toString);
        }
    }

    @ParameterizedTest
    @EnumSource(WorkdayFilter.class)
    @DisplayName("Every workday keeps the work mode WorkSchedule gives it")
    void modesFromWorkSchedule(WorkdayFilter filter) {
        for (WorkSchedule schedule : List.of(WEEKLY_3X1, WEDNESDAYS)) {
            for (ICalendarExportRequest.Workday workday : year(2027, schedule, filter).getWorkdays()) {
                assertEquals(schedule.getWorkMode(workday.date()), workday.mode(), workday::toString);
                assertTrue(filter.includes(workday.mode()));
            }
        }
    }

    @Test
    @DisplayName("The filters split the workdays: on-site and remote together are all of them, without overlap")
    void filtersPartition() {
        for (WorkSchedule schedule : List.of(WEEKLY_3X1, WEDNESDAYS)) {
            List<LocalDate> onSite = dates(year(2027, schedule, WorkdayFilter.ON_SITE_ONLY));
            List<LocalDate> remote = dates(year(2027, schedule, WorkdayFilter.REMOTE_ONLY));
            List<LocalDate> both = dates(year(2027, schedule, WorkdayFilter.ON_SITE_AND_REMOTE));
            List<LocalDate> merged = new ArrayList<>(onSite);
            merged.addAll(remote);
            merged.sort(null);
            assertAll(
                    () -> assertEquals(both, merged),
                    () -> assertEquals(schedule == WEEKLY_3X1 ? 260 : 261, both.size(),
                            "the weekdays of 2027, without the one before the reference"),
                    () -> assertTrue(new HashSet<>(onSite).stream().noneMatch(remote::contains)));
        }
    }

    // ---- ICS-02: worked examples ------------------------------------------------------------

    @Test
    @DisplayName("3×1 from the week of January 3, 2027: January holds 5 on-site and 15 remote workdays, none before the reference")
    void weeklyExample() {
        assertAll(
                () -> assertEquals(datesOf(2027, 1, 4, 5, 6, 7, 8), dates(month(2027, 1, WEEKLY_3X1, WorkdayFilter.ON_SITE_ONLY))),
                () -> assertEquals(datesOf(2027, 1, 11, 12, 13, 14, 15, 18, 19, 20, 21, 22, 25, 26, 27, 28, 29),
                        dates(month(2027, 1, WEEKLY_3X1, WorkdayFilter.REMOTE_ONLY))),
                () -> assertEquals(20, month(2027, 1, WEEKLY_3X1, WorkdayFilter.ON_SITE_AND_REMOTE).getWorkdays().size()),
                // The next on-site week starts on Sunday, January 31: its days are in February.
                () -> assertEquals(datesOf(2027, 2, 1, 2, 3, 4, 5),
                        dates(month(2027, 2, WEEKLY_3X1, WorkdayFilter.ON_SITE_ONLY))));
    }

    @Test
    @DisplayName("Wednesdays every 4 weeks from November 29, 2026: December 2 and 30, then January 27 only")
    void singleDayExample() {
        assertAll(
                () -> assertEquals(datesOf(2026, 12, 2, 30), dates(month(2026, 12, WEDNESDAYS, WorkdayFilter.ON_SITE_ONLY))),
                () -> assertEquals(datesOf(2027, 1, 27), dates(month(2027, 1, WEDNESDAYS, WorkdayFilter.ON_SITE_ONLY))),
                () -> assertEquals(23 - 2, month(2026, 12, WEDNESDAYS, WorkdayFilter.REMOTE_ONLY).getWorkdays().size(),
                        "December 2026 has 23 weekdays; two of them on-site"),
                () -> assertEquals(List.of(new ICalendarExportRequest.Workday(LocalDate.of(2027, 1, 27), WorkMode.ON_SITE)),
                        month(2027, 1, WEDNESDAYS, WorkdayFilter.ON_SITE_ONLY).getWorkdays()));
    }

    // ---- ICS-03: date boundaries ------------------------------------------------------------

    @Test
    @DisplayName("Only the dates of the period: no adjacent-month days, no weekends, no duplicates, in order")
    void onlyThePeriod() {
        for (WorkSchedule schedule : List.of(WEEKLY_3X1, WEDNESDAYS)) {
            for (int monthValue = 1; monthValue <= 12; monthValue++) {
                YearMonth yearMonth = YearMonth.of(2026, monthValue);
                List<LocalDate> workdays = dates(month(2026, monthValue, schedule, WorkdayFilter.ON_SITE_AND_REMOTE));
                assertAll(yearMonth.toString(),
                        () -> assertTrue(workdays.stream().allMatch(date -> YearMonth.from(date).equals(yearMonth))),
                        () -> assertTrue(workdays.stream().noneMatch(date -> date.getDayOfWeek().getValue() >= 6)),
                        () -> assertEquals(workdays.size(), new HashSet<>(workdays).size()),
                        () -> assertEquals(workdays.stream().sorted().toList(), workdays));
            }
        }
    }

    @Test
    @DisplayName("A year is the union of its twelve months, for each filter and schedule")
    void yearIsItsMonths() {
        for (WorkSchedule schedule : List.of(WEEKLY_3X1, WEDNESDAYS, new WorkSchedule(LocalDate.of(2026, 12, 27), 1, 2))) {
            for (WorkdayFilter filter : WorkdayFilter.values()) {
                for (int year : new int[] {2024, 2026, 2027}) {
                    List<ICalendarExportRequest.Workday> months = new ArrayList<>();
                    for (int monthValue = 1; monthValue <= 12; monthValue++) {
                        months.addAll(month(year, monthValue, schedule, filter).getWorkdays());
                    }
                    assertEquals(months, year(year, schedule, filter).getWorkdays());
                }
            }
        }
    }

    @Test
    @DisplayName("Leap years: February 29, 2024 is a workday; 2024 has 262 weekdays and February 21")
    void leapYear() {
        WorkSchedule schedule = new WorkSchedule(LocalDate.of(2023, 12, 31), 3, 1);
        List<LocalDate> february = dates(month(2024, 2, schedule, WorkdayFilter.ON_SITE_AND_REMOTE));
        assertAll(
                () -> assertTrue(february.contains(LocalDate.of(2024, 2, 29))),
                () -> assertEquals(21, february.size()),
                () -> assertEquals(262, year(2024, schedule, WorkdayFilter.ON_SITE_AND_REMOTE).getWorkdays().size()),
                () -> assertEquals(LocalDate.of(2024, 2, 29), february.getLast()));
    }

    @Test
    @DisplayName("An on-site block across the new year: its December days in one year, its January days in the next")
    void blockAcrossYears() {
        // On-site weeks of December 27, 2026 and January 3, 2027: a 1×2 cycle starting December 27.
        WorkSchedule schedule = new WorkSchedule(LocalDate.of(2026, 12, 27), 1, 2);
        List<LocalDate> december = dates(month(2026, 12, schedule, WorkdayFilter.ON_SITE_ONLY));
        List<LocalDate> january = dates(month(2027, 1, schedule, WorkdayFilter.ON_SITE_ONLY));
        assertAll(
                () -> assertEquals(datesOf(2026, 12, 28, 29, 30, 31), december.subList(december.size() - 4, december.size())),
                () -> assertEquals(datesOf(2027, 1, 1, 4, 5, 6, 7, 8), january.subList(0, 6)),
                () -> assertEquals(LocalDate.of(2026, 12, 31), dates(year(2026, schedule, WorkdayFilter.ON_SITE_ONLY)).getLast()),
                () -> assertEquals(LocalDate.of(2027, 1, 1), dates(year(2027, schedule, WorkdayFilter.ON_SITE_ONLY)).getFirst()));
    }

    @Test
    @DisplayName("Dates long after the reference have a work mode; those before it have none, however long before")
    void farFromReference() {
        Weekly pattern = new Weekly(SUNDAY_JANUARY_3_2027, 3, 1);
        for (int year : new int[] {1901, 1999, 2100, 2399}) {
            assertEquals(expected(LocalDate.of(year, 1, 1), LocalDate.of(year + 1, 1, 1), SUNDAY_JANUARY_3_2027, pattern::modeOf,
                    WorkdayFilter.ON_SITE_ONLY), year(year, WEEKLY_3X1, WorkdayFilter.ON_SITE_ONLY).getWorkdays());
        }
    }

    @Test
    @DisplayName("A month entirely inside a long remote block has no on-site workday, and an empty request is allowed")
    void noMatches() {
        WorkSchedule schedule = new WorkSchedule(SUNDAY_JANUARY_3_2027, 52, 1);
        ICalendarExportRequest march = month(2027, 3, schedule, WorkdayFilter.ON_SITE_ONLY);
        assertAll(
                () -> assertEquals(List.of(), march.getWorkdays()),
                () -> assertEquals(23, month(2027, 3, schedule, WorkdayFilter.REMOTE_ONLY).getWorkdays().size()));
    }

    // ---- Supported years -------------------------------------------------------------------

    @Nested
    @DisplayName("Supported years: an iCalendar date has four digits")
    class Years {

        /** From the Sunday before Monday, January 1, 0001. */
        private static final WorkSchedule FIRST = new WorkSchedule(LocalDate.of(0, 12, 31), 3, 1);

        @Test
        @DisplayName("January 0001 to November 9999, and the years 0001 to 9998, can be exported")
        void supported() {
            assertAll(
                    () -> assertEquals(LocalDate.of(1, 1, 1), dates(month(1, 1, FIRST, WorkdayFilter.ON_SITE_AND_REMOTE)).getFirst()),
                    () -> assertEquals(LocalDate.of(9999, 11, 30),
                            dates(month(9999, 11, WEEKLY_3X1, WorkdayFilter.ON_SITE_AND_REMOTE)).getLast()),
                    () -> assertEquals(LocalDate.of(1, 1, 1), dates(year(1, FIRST, WorkdayFilter.ON_SITE_AND_REMOTE)).getFirst()),
                    () -> assertEquals(LocalDate.of(9998, 12, 31),
                            dates(year(9998, WEEKLY_3X1, WorkdayFilter.ON_SITE_AND_REMOTE)).getLast()));
        }

        @Test
        @DisplayName("December 9999, the year 9999, year 0, negative and huge years are refused with a message")
        void refused() {
            List<CalendarExportRequest> outside = List.of(
                    CalendarExportRequest.forMonth(YearMonth.of(9999, 12), WEEKLY_3X1, Horizons.EVERYTHING),
                    CalendarExportRequest.forYear(Year.of(9999), WEEKLY_3X1, Horizons.EVERYTHING),
                    CalendarExportRequest.forMonth(YearMonth.of(0, 12), WEEKLY_3X1, Horizons.EVERYTHING),
                    CalendarExportRequest.forYear(Year.of(-1), WEEKLY_3X1, Horizons.EVERYTHING),
                    CalendarExportRequest.forYear(Year.of(Year.MAX_VALUE), WEEKLY_3X1, Horizons.EVERYTHING),
                    CalendarExportRequest.forMonth(YearMonth.of(Year.MIN_VALUE, 1), WEEKLY_3X1, Horizons.EVERYTHING));
            for (CalendarExportRequest period : outside) {
                assertFalse(ICalendarExportRequest.isSupported(period), period::toString);
                IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                        () -> ICalendarExportRequest.of(period, WorkdayFilter.ON_SITE_ONLY));
                assertTrue(refused.getMessage().startsWith(period.getPeriodTitle() + " cannot be exported to iCalendar"),
                        refused.getMessage());
            }
        }
    }

    // ---- Names, equality -------------------------------------------------------------------

    @Test
    @DisplayName("File names come from the origin and the period, zero-padded, whatever the filter or the default locale")
    void fileNames() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG-u-nu-arab"));
            assertAll(
                    () -> assertEquals("work-calendar-2027-01.ics", month(2027, 1, WEEKLY_3X1, WorkdayFilter.ON_SITE_ONLY).getDefaultFileName()),
                    () -> assertEquals("work-calendar-2027-01.ics", month(2027, 1, WEEKLY_3X1, WorkdayFilter.REMOTE_ONLY).getDefaultFileName()),
                    () -> assertEquals("work-calendar-2027.ics", year(2027, WEDNESDAYS, WorkdayFilter.ON_SITE_AND_REMOTE).getDefaultFileName()),
                    () -> assertEquals("work-calendar-0001-03.ics", month(1, 3, WEEKLY_3X1, WorkdayFilter.ON_SITE_ONLY).getDefaultFileName()),
                    () -> assertEquals("January 2027", month(2027, 1, WEEKLY_3X1, WorkdayFilter.ON_SITE_ONLY).getPeriodTitle()),
                    () -> assertEquals("work-calendar-2027-01.pdf",
                            CalendarExportRequest.forMonth(YearMonth.of(2027, 1), WEEKLY_3X1, Horizons.EVERYTHING).getDefaultFileName(),
                            "the PDF name differs in the extension only"));
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    @DisplayName("Equality by period, schedule and filter; nulls are refused")
    void equalityAndNulls() {
        CalendarExportRequest january = CalendarExportRequest.forMonth(YearMonth.of(2027, 1), WEEKLY_3X1, Horizons.EVERYTHING);
        assertAll(
                () -> assertEquals(ICalendarExportRequest.of(january, WorkdayFilter.ON_SITE_ONLY),
                        ICalendarExportRequest.of(january, WorkdayFilter.ON_SITE_ONLY)),
                () -> assertEquals(ICalendarExportRequest.of(january, WorkdayFilter.ON_SITE_ONLY).hashCode(),
                        ICalendarExportRequest.of(january, WorkdayFilter.ON_SITE_ONLY).hashCode()),
                () -> assertNotEquals(ICalendarExportRequest.of(january, WorkdayFilter.ON_SITE_ONLY),
                        ICalendarExportRequest.of(january, WorkdayFilter.REMOTE_ONLY)),
                () -> assertThrows(NullPointerException.class, () -> ICalendarExportRequest.of(null, WorkdayFilter.ON_SITE_ONLY)),
                () -> assertThrows(NullPointerException.class, () -> ICalendarExportRequest.of(january, null)),
                () -> assertThrows(UnsupportedOperationException.class,
                        () -> ICalendarExportRequest.of(january, WorkdayFilter.ON_SITE_ONLY).getWorkdays().clear()));
    }
}
