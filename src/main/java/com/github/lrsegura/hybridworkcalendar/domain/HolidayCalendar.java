package com.github.lrsegura.hybridworkcalendar.domain;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Immutable collection of registered holidays, at most one per date, and the single answer to
 * whether a date is a working day for vacations. Holidays are independent of the work schedule:
 * they never change how {@link WorkSchedule} classifies a date.
 */
public final class HolidayCalendar {

    private static final HolidayCalendar EMPTY = new HolidayCalendar(new TreeMap<>());

    private final NavigableMap<LocalDate, Holiday> holidays;

    private HolidayCalendar(NavigableMap<LocalDate, Holiday> holidays) {
        this.holidays = holidays;
    }

    /** The calendar without holidays. */
    public static HolidayCalendar empty() {
        return EMPTY;
    }

    /**
     * Creates a calendar with a copy of the given holidays, in any order.
     *
     * @throws NullPointerException     if the collection or a holiday is null
     * @throws IllegalArgumentException if two holidays have the same date
     */
    public static HolidayCalendar of(Collection<Holiday> holidays) {
        Objects.requireNonNull(holidays, "Holidays must not be null.");
        NavigableMap<LocalDate, Holiday> byDate = new TreeMap<>();
        for (Holiday holiday : holidays) {
            Objects.requireNonNull(holiday, "Holiday must not be null.");
            if (byDate.putIfAbsent(holiday.date(), holiday) != null) {
                throw new IllegalArgumentException("Two holidays have the same date: " + holiday.date() + ".");
            }
        }
        return byDate.isEmpty() ? EMPTY : new HolidayCalendar(byDate);
    }

    /** The holidays in date order. */
    public List<Holiday> getHolidays() {
        return List.copyOf(holidays.values());
    }

    public boolean isEmpty() {
        return holidays.isEmpty();
    }

    /** The holiday registered on a date, if any. */
    public Optional<Holiday> find(LocalDate date) {
        return Optional.ofNullable(holidays.get(Objects.requireNonNull(date, "Date must not be null.")));
    }

    public boolean isHoliday(LocalDate date) {
        return find(date).isPresent();
    }

    /**
     * Tells whether a date is a working day: Monday to Friday and not a registered holiday. A
     * holiday on a weekend changes nothing.
     */
    public boolean isWorkingDay(LocalDate date) {
        return !CalendarMonth.isWeekend(date) && !isHoliday(date);
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof HolidayCalendar that && holidays.equals(that.holidays);
    }

    @Override
    public int hashCode() {
        return holidays.hashCode();
    }

    /** Only the number of holidays: dates and names are the user's and do not belong in a log. */
    @Override
    public String toString() {
        return "HolidayCalendar[" + holidays.size() + " holidays]";
    }
}
