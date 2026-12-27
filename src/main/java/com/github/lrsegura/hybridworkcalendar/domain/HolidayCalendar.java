package com.github.lrsegura.hybridworkcalendar.domain;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Immutable collection of the registered days of both categories, public holidays and company days
 * off, at most one of each per date, and the single answer to whether a date is a working day for
 * vacations. The categories are kept apart: a date with both has two entries and is still one
 * non-working day. They are independent of the work schedule and never change how
 * {@link WorkSchedule} classifies a date.
 */
public final class HolidayCalendar {

    private static final HolidayCalendar EMPTY = new HolidayCalendar(new TreeMap<>(), new TreeMap<>());

    private final NavigableMap<LocalDate, Holiday> holidays;
    private final NavigableMap<LocalDate, CompanyDayOff> companyDays;

    private HolidayCalendar(NavigableMap<LocalDate, Holiday> holidays, NavigableMap<LocalDate, CompanyDayOff> companyDays) {
        this.holidays = holidays;
        this.companyDays = companyDays;
    }

    /** The calendar without registered days. */
    public static HolidayCalendar empty() {
        return EMPTY;
    }

    /**
     * Creates a calendar with a copy of the given days, of one category or both, in any order.
     *
     * @throws NullPointerException     if the collection or a day is null
     * @throws IllegalArgumentException if two days of a category have the same date
     */
    public static HolidayCalendar of(Collection<? extends RegisteredDay> days) {
        Objects.requireNonNull(days, "Holidays must not be null.");
        NavigableMap<LocalDate, Holiday> holidays = new TreeMap<>();
        NavigableMap<LocalDate, CompanyDayOff> companyDays = new TreeMap<>();
        for (RegisteredDay day : days) {
            Objects.requireNonNull(day, "Holiday must not be null.");
            RegisteredDay sameDate = switch (day) {
                case Holiday holiday -> holidays.putIfAbsent(holiday.date(), holiday);
                case CompanyDayOff companyDay -> companyDays.putIfAbsent(companyDay.date(), companyDay);
            };
            if (sameDate != null) {
                throw new IllegalArgumentException("Two days of the category " + day.category() + " have the same date: "
                        + day.date() + ".");
            }
        }
        return holidays.isEmpty() && companyDays.isEmpty() ? EMPTY : new HolidayCalendar(holidays, companyDays);
    }

    /** The public holidays in date order. */
    public List<Holiday> getHolidays() {
        return List.copyOf(holidays.values());
    }

    /** The company days off in date order. */
    public List<CompanyDayOff> getCompanyDays() {
        return List.copyOf(companyDays.values());
    }

    /** The days of a category in date order. */
    public List<? extends RegisteredDay> getDays(DayCategory category) {
        return switch (category) {
            case PUBLIC_HOLIDAY -> getHolidays();
            case COMPANY_DAY_OFF -> getCompanyDays();
        };
    }

    /** Whether no day of either category is registered. */
    public boolean isEmpty() {
        return holidays.isEmpty() && companyDays.isEmpty();
    }

    /** The public holiday registered on a date, if any. */
    public Optional<Holiday> find(LocalDate date) {
        return Optional.ofNullable(holidays.get(Objects.requireNonNull(date, "Date must not be null.")));
    }

    /** The company day off registered on a date, if any. */
    public Optional<CompanyDayOff> findCompanyDay(LocalDate date) {
        return Optional.ofNullable(companyDays.get(Objects.requireNonNull(date, "Date must not be null.")));
    }

    public boolean isHoliday(LocalDate date) {
        return find(date).isPresent();
    }

    public boolean isCompanyDay(LocalDate date) {
        return findCompanyDay(date).isPresent();
    }

    /** Whether a day of a category is registered from one date to another, both included. */
    public boolean hasDaysBetween(DayCategory category, LocalDate first, LocalDate last) {
        NavigableMap<LocalDate, ? extends RegisteredDay> days = category == DayCategory.PUBLIC_HOLIDAY ? holidays
                : companyDays;
        LocalDate next = days.ceilingKey(first);
        return next != null && !next.isAfter(last);
    }

    /**
     * Tells whether a date is a working day: Monday to Friday, and neither a registered public
     * holiday nor a company day off. A day registered on a weekend changes nothing.
     */
    public boolean isWorkingDay(LocalDate date) {
        return !CalendarMonth.isWeekend(date) && !isHoliday(date) && !isCompanyDay(date);
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof HolidayCalendar that && holidays.equals(that.holidays)
                && companyDays.equals(that.companyDays);
    }

    @Override
    public int hashCode() {
        return Objects.hash(holidays, companyDays);
    }

    /** Only the number of days: dates and names are the user's and do not belong in a log. */
    @Override
    public String toString() {
        return "HolidayCalendar[" + holidays.size() + " holidays, " + companyDays.size() + " company days off]";
    }
}
