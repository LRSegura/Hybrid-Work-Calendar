package com.github.lrsegura.hybridworkcalendar.domain;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Immutable date model of one visible month: a stable grid of six weeks (rows) by seven days
 * (columns, Sunday to Saturday), always holding 42 consecutive dates.
 *
 * <p>Rows are identified by their real Sunday, using the same week convention as
 * {@link WorkSchedule}, so a week shared by two months or years has the same identity in both
 * grids. This class knows nothing about work modes or Swing.
 */
public final class CalendarMonth {

    public static final int WEEK_COUNT = 6;
    public static final int DAYS_PER_WEEK = 7;
    public static final int CELL_COUNT = WEEK_COUNT * DAYS_PER_WEEK;

    private static final DateTimeFormatter DISPLAY_NAME_FORMATTER =
            DateTimeFormatter.ofPattern("MMMM uuuu", Locale.ENGLISH);

    private final YearMonth yearMonth;
    private final LocalDate firstVisibleDay;

    /**
     * Creates the grid of the given month.
     *
     * @param yearMonth the visible month
     * @throws NullPointerException if {@code yearMonth} is null
     */
    public CalendarMonth(YearMonth yearMonth) {
        this.yearMonth = Objects.requireNonNull(yearMonth, "Month must not be null.");
        this.firstVisibleDay = WorkSchedule.weekStartOf(yearMonth.atDay(1));
    }

    /**
     * Tells whether a date is a non-working day (Saturday or Sunday).
     *
     * @param date any date
     * @return true for Saturday and Sunday
     * @throws NullPointerException if {@code date} is null
     */
    public static boolean isWeekend(LocalDate date) {
        DayOfWeek dayOfWeek = Objects.requireNonNull(date, "Date must not be null.").getDayOfWeek();
        return dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY;
    }

    public YearMonth getYearMonth() {
        return yearMonth;
    }

    /** Returns the English month and year, for example {@code January 2027}. */
    public String getDisplayName() {
        return yearMonth.format(DISPLAY_NAME_FORMATTER);
    }

    public CalendarMonth previous() {
        return new CalendarMonth(yearMonth.minusMonths(1));
    }

    public CalendarMonth next() {
        return new CalendarMonth(yearMonth.plusMonths(1));
    }

    /** Returns the Sunday on or before the first day of the month: the first cell of the grid. */
    public LocalDate getFirstVisibleDay() {
        return firstVisibleDay;
    }

    /** Returns the Saturday that closes the grid: the last of its 42 cells. */
    public LocalDate getLastVisibleDay() {
        return firstVisibleDay.plusDays(CELL_COUNT - 1);
    }

    /** Returns the 42 consecutive dates of the grid, in row-major order. */
    public List<LocalDate> getDates() {
        List<LocalDate> dates = new ArrayList<>(CELL_COUNT);
        for (int index = 0; index < CELL_COUNT; index++) {
            dates.add(firstVisibleDay.plusDays(index));
        }
        return List.copyOf(dates);
    }

    /** Returns the six Sundays that identify the rows of the grid. */
    public List<LocalDate> getWeekStarts() {
        List<LocalDate> weekStarts = new ArrayList<>(WEEK_COUNT);
        for (int row = 0; row < WEEK_COUNT; row++) {
            weekStarts.add(getWeekStart(row));
        }
        return List.copyOf(weekStarts);
    }

    /**
     * Returns the Sunday that identifies a row.
     *
     * @param row row index, from 0 to 5
     * @throws IndexOutOfBoundsException if the row is out of range
     */
    public LocalDate getWeekStart(int row) {
        Objects.checkIndex(row, WEEK_COUNT);
        return firstVisibleDay.plusWeeks(row);
    }

    /**
     * Returns the date shown in a cell.
     *
     * @param row    row index, from 0 to 5
     * @param column column index, from 0 (Sunday) to 6 (Saturday)
     * @throws IndexOutOfBoundsException if the row or column is out of range
     */
    public LocalDate getDate(int row, int column) {
        Objects.checkIndex(column, DAYS_PER_WEEK);
        return getWeekStart(row).plusDays(column);
    }

    /**
     * Tells whether a date belongs to the visible month, as opposed to an adjacent month.
     *
     * @throws NullPointerException if {@code date} is null
     */
    public boolean isInMonth(LocalDate date) {
        return YearMonth.from(Objects.requireNonNull(date, "Date must not be null.")).equals(yearMonth);
    }

    /**
     * Tells whether a date is shown in one of the 42 cells, including adjacent-month days.
     *
     * @throws NullPointerException if {@code date} is null
     */
    public boolean contains(LocalDate date) {
        Objects.requireNonNull(date, "Date must not be null.");
        return !date.isBefore(firstVisibleDay) && !date.isAfter(getLastVisibleDay());
    }

    /**
     * Tells whether the week identified by a Sunday is one of the six rows.
     *
     * @param weekStart the Sunday that identifies a week
     * @throws NullPointerException     if {@code weekStart} is null
     * @throws IllegalArgumentException if {@code weekStart} is not a Sunday
     */
    public boolean containsWeek(LocalDate weekStart) {
        Objects.requireNonNull(weekStart, "Week start must not be null.");
        if (weekStart.getDayOfWeek() != WorkSchedule.WEEK_START) {
            throw new IllegalArgumentException("Week start must be a Sunday, but was " + weekStart + ".");
        }
        return contains(weekStart);
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof CalendarMonth that && yearMonth.equals(that.yearMonth);
    }

    @Override
    public int hashCode() {
        return yearMonth.hashCode();
    }

    @Override
    public String toString() {
        return "CalendarMonth[" + yearMonth + "]";
    }
}
