package com.github.lrsegura.hybridworkcalendar.export;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.Year;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.github.lrsegura.hybridworkcalendar.domain.CalendarMonth;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarOverlay;
import com.github.lrsegura.hybridworkcalendar.domain.Horizons;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.export.PrintedMonth.Day;
import com.github.lrsegura.hybridworkcalendar.export.PrintedMonth.Kind;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/** The printed classification of a month, before any drawing. */
class PrintedMonthTest {

    private static final WorkSchedule WEEKLY_3X1 = new WorkSchedule(LocalDate.of(2027, 1, 3), 3, 1);

    @Test
    @DisplayName("42 slots Sunday first: adjacent months blank, weekends non-working, weekdays from the schedule")
    void january2027() {
        PrintedMonth month = PrintedMonth.of(YearMonth.of(2027, 1), WEEKLY_3X1, CalendarOverlay.NONE, Horizons.EVERYTHING);
        List<Day> days = month.getDays();
        assertAll(
                () -> assertEquals(CalendarMonth.CELL_COUNT, days.size()),
                // January 1, 2027 is a Friday: five blank slots before it.
                () -> assertEquals(List.of(Kind.BLANK, Kind.BLANK, Kind.BLANK, Kind.BLANK, Kind.BLANK),
                        days.subList(0, 5).stream().map(Day::kind).toList()),
                () -> assertNull(days.getFirst().date()),
                () -> assertEquals(new Day(LocalDate.of(2027, 1, 1), Kind.BEFORE_CYCLE), month.getDay(0, 5)),
                () -> assertEquals(new Day(LocalDate.of(2027, 1, 2), Kind.NON_WORKING), month.getDay(0, 6)),
                () -> assertEquals(new Day(LocalDate.of(2027, 1, 4), Kind.ON_SITE), month.getDay(1, 1)),
                () -> assertEquals(new Day(LocalDate.of(2027, 1, 11), Kind.REMOTE), month.getDay(2, 1)),
                () -> assertEquals(new Day(LocalDate.of(2027, 1, 31), Kind.NON_WORKING), month.getDay(5, 0)),
                () -> assertEquals(Kind.BLANK, month.getDay(5, 1).kind()),
                () -> assertThrows(IndexOutOfBoundsException.class, () -> month.getDay(6, 0)),
                () -> assertThrows(IndexOutOfBoundsException.class, () -> month.getDay(0, 7)));
    }

    @Test
    @DisplayName("Weekends are non-working even in an on-site week, where the domain would say on-site")
    void weekendsNeverClassified() {
        PrintedMonth month = PrintedMonth.of(YearMonth.of(2027, 1), WEEKLY_3X1, CalendarOverlay.NONE, Horizons.EVERYTHING);
        // Sunday 3 starts the on-site week; Saturday 9 ends it.
        assertAll(
                () -> assertEquals(Kind.NON_WORKING, month.getDay(1, 0).kind()),
                () -> assertEquals(Kind.NON_WORKING, month.getDay(1, 6).kind()));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(ints = {2024, 2027, 2100, 2000})
    @DisplayName("The twelve printed months hold every date of the year exactly once, February 29 in leap years")
    void wholeYear(int value) {
        Year year = Year.of(value);
        List<LocalDate> dates = new ArrayList<>();
        for (Month month : Month.values()) {
            PrintedMonth printed = PrintedMonth.of(year.atMonth(month), WEEKLY_3X1, CalendarOverlay.NONE, Horizons.EVERYTHING);
            for (int row = 0; row < CalendarMonth.WEEK_COUNT; row++) {
                for (int column = 0; column < CalendarMonth.DAYS_PER_WEEK; column++) {
                    Day day = printed.getDay(row, column);
                    if (day.date() != null) {
                        assertEquals(month, day.date().getMonth());
                        assertEquals(column, day.date().getDayOfWeek().getValue() % 7, day.date().toString());
                        dates.add(day.date());
                    }
                }
            }
        }
        Set<LocalDate> distinct = new HashSet<>(dates);
        assertAll(
                () -> assertEquals(year.length(), dates.size()),
                () -> assertEquals(dates.size(), distinct.size()),
                () -> assertEquals(year.isLeap(), distinct.stream()
                        .anyMatch(date -> date.getMonth() == Month.FEBRUARY && date.getDayOfMonth() == 29)));
    }

    @Test
    @DisplayName("Single-day schedule: one on-site working day per four weeks, the rest remote")
    void singleDay() {
        WorkSchedule wednesday = WorkSchedule.singleDayEveryFourWeeks(LocalDate.of(2026, 11, 29), DayOfWeek.WEDNESDAY);
        PrintedMonth december = PrintedMonth.of(YearMonth.of(2026, 12), wednesday, CalendarOverlay.NONE, Horizons.EVERYTHING);
        List<LocalDate> onSite = december.getDays().stream().filter(day -> day.kind() == Kind.ON_SITE).map(Day::date).toList();
        assertAll(
                () -> assertEquals(List.of(LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 30)), onSite),
                () -> assertEquals(21, december.getDays().stream().filter(day -> day.kind() == Kind.REMOTE).count()),
                () -> assertTrue(december.getDays().stream().filter(day -> day.kind() == Kind.NON_WORKING)
                        .allMatch(day -> day.date().getDayOfWeek() == DayOfWeek.SATURDAY
                                || day.date().getDayOfWeek() == DayOfWeek.SUNDAY)));
    }

    @Test
    @DisplayName("A blank slot has no date, and only a blank slot")
    void blankMeansNoDate() {
        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> new Day(LocalDate.of(2027, 1, 1), Kind.BLANK)),
                () -> assertThrows(IllegalArgumentException.class, () -> new Day(null, Kind.REMOTE)),
                () -> assertThrows(NullPointerException.class, () -> PrintedMonth.of(YearMonth.of(2027, 1), WEEKLY_3X1, CalendarOverlay.NONE, null)));
    }

    @Test
    @DisplayName("Schedule descriptions: counts in words, singular and plural, ISO dates, ASCII only")
    void descriptions() {
        WorkSchedule friday = WorkSchedule.singleDayEveryFourWeeks(LocalDate.of(2026, 11, 29), DayOfWeek.FRIDAY);
        List<String> longest = ScheduleDescription.lines(new WorkSchedule(LocalDate.of(2026, 1, 4), 52, 52), Messages.english());
        assertAll(
                () -> assertEquals(List.of("Weekly cycle: 1 remote week + 1 on-site week, repeating",
                                "Reference: week starting Sunday 2026-12-27, the first on-site week of the cycle"),
                        ScheduleDescription.lines(new WorkSchedule(LocalDate.of(2026, 12, 27), 1, 1), Messages.english())),
                () -> assertEquals("Weekly cycle: 52 remote weeks + 52 on-site weeks, repeating", longest.getFirst()),
                () -> assertEquals(List.of("One on-site day every 4 weeks: Friday; every other working day is remote",
                                "Reference: on-site on Friday 2026-12-04 (week starting Sunday 2026-11-29), then every 28 days"),
                        ScheduleDescription.lines(friday, Messages.english())),
                () -> assertTrue(ScheduleDescription.lines(friday, Messages.english()).stream()
                        .allMatch(line -> line.chars().allMatch(character -> character >= 0x20 && character < 0x7F))));
    }
}
