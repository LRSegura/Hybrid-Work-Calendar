package com.github.lrsegura.hybridworkcalendar.export;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import com.github.lrsegura.hybridworkcalendar.domain.CalendarMonth;
import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;

/**
 * What a printed month shows, before any drawing: the 42 slots of the {@link CalendarMonth} grid,
 * Sunday first, each with its kind. Only the dates of the month are printed; the slots of the
 * adjacent months are blank, so every date appears once in a printed month and once in a printed
 * year. Saturdays and Sundays are non-working days; every other date takes its work mode from
 * {@link WorkSchedule}, which is asked only about the working days of the month.
 */
final class PrintedMonth {

    /** How a slot is printed. */
    enum Kind {
        /** A slot of an adjacent month: no date, no classification. */
        BLANK,
        /** Saturday or Sunday of the month. */
        NON_WORKING,
        REMOTE,
        ON_SITE
    }

    /**
     * One slot of the grid.
     *
     * @param date the date, or null for a blank slot
     * @param kind how the slot is printed
     */
    record Day(LocalDate date, Kind kind) {

        Day {
            Objects.requireNonNull(kind, "Kind must not be null.");
            if ((date == null) != (kind == Kind.BLANK)) {
                throw new IllegalArgumentException("Only a blank slot has no date: " + date + ", " + kind + ".");
            }
        }
    }

    private final YearMonth yearMonth;
    private final List<Day> days;

    private PrintedMonth(YearMonth yearMonth, List<Day> days) {
        this.yearMonth = yearMonth;
        this.days = List.copyOf(days);
    }

    /**
     * Classifies the slots of a month.
     *
     * @param yearMonth the month to print
     * @param schedule  the active schedule
     */
    static PrintedMonth of(YearMonth yearMonth, WorkSchedule schedule) {
        Objects.requireNonNull(schedule, "Schedule must not be null.");
        CalendarMonth month = new CalendarMonth(yearMonth);
        List<Day> days = new ArrayList<>(CalendarMonth.CELL_COUNT);
        for (LocalDate date : month.getDates()) {
            if (!month.isInMonth(date)) {
                days.add(new Day(null, Kind.BLANK));
            } else if (CalendarMonth.isWeekend(date)) {
                // The domain classifies weekends too, but they are never printed with a work mode.
                days.add(new Day(date, Kind.NON_WORKING));
            } else {
                days.add(new Day(date, schedule.getWorkMode(date) == WorkMode.ON_SITE ? Kind.ON_SITE : Kind.REMOTE));
            }
        }
        return new PrintedMonth(yearMonth, days);
    }

    YearMonth getYearMonth() {
        return yearMonth;
    }

    /** The full English month name, such as {@code January}. */
    String getMonthName() {
        return yearMonth.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH);
    }

    /** The 42 slots, row by row, each row from Sunday to Saturday. */
    List<Day> getDays() {
        return days;
    }

    Day getDay(int row, int column) {
        if (row < 0 || row >= CalendarMonth.WEEK_COUNT || column < 0 || column >= CalendarMonth.DAYS_PER_WEEK) {
            throw new IndexOutOfBoundsException("No slot at row " + row + ", column " + column + ".");
        }
        return days.get(row * CalendarMonth.DAYS_PER_WEEK + column);
    }
}
