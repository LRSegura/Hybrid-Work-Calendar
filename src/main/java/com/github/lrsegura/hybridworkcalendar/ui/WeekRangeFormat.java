package com.github.lrsegura.hybridworkcalendar.ui;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;

import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;

/**
 * English description of a Sunday-to-Saturday week, for example {@code Dec 13 – Dec 19, 2026}.
 */
final class WeekRangeFormat {

    private static final DateTimeFormatter MONTH_DAY = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH);
    private static final DateTimeFormatter MONTH_DAY_YEAR =
            DateTimeFormatter.ofPattern("MMM d, uuuu", Locale.ENGLISH);

    private WeekRangeFormat() {
    }

    /**
     * Formats the week starting on the given Sunday.
     *
     * @param weekStart the Sunday that identifies the week
     * @return the range from Sunday to Saturday; the year is shown once unless the week spans two years
     * @throws NullPointerException     if {@code weekStart} is null
     * @throws IllegalArgumentException if {@code weekStart} is not a Sunday
     */
    static String format(LocalDate weekStart) {
        Objects.requireNonNull(weekStart, "Week start must not be null.");
        if (weekStart.getDayOfWeek() != WorkSchedule.WEEK_START) {
            throw new IllegalArgumentException("Week start must be a Sunday, but was " + weekStart + ".");
        }
        LocalDate weekEnd = weekStart.plusDays(6);
        DateTimeFormatter startFormatter = weekStart.getYear() == weekEnd.getYear() ? MONTH_DAY : MONTH_DAY_YEAR;
        return weekStart.format(startFormatter) + " – " + weekEnd.format(MONTH_DAY_YEAR);
    }
}
