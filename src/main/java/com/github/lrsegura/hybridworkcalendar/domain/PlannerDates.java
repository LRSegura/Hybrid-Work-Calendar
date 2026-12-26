package com.github.lrsegura.hybridworkcalendar.domain;

import java.time.LocalDate;
import java.util.Objects;

/**
 * The dates holidays and vacations may use: the years 0001 to 9999, those an iCalendar file can
 * hold. It bounds every iteration of the planner; the calendar itself can show any year.
 */
public final class PlannerDates {

    public static final LocalDate FIRST = LocalDate.of(1, 1, 1);
    public static final LocalDate LAST = LocalDate.of(9999, 12, 31);

    private PlannerDates() {
    }

    /**
     * Tells whether a date can be used for a holiday or a vacation.
     *
     * @throws NullPointerException if {@code date} is null
     */
    public static boolean isSupported(LocalDate date) {
        Objects.requireNonNull(date, "Date must not be null.");
        return !date.isBefore(FIRST) && !date.isAfter(LAST);
    }

    static LocalDate requireSupported(LocalDate date, String fieldName) {
        Objects.requireNonNull(date, fieldName + " must not be null.");
        if (!isSupported(date)) {
            throw new IllegalArgumentException(
                    fieldName + " must be between " + FIRST + " and " + LAST + ", but was " + date + ".");
        }
        return date;
    }
}
