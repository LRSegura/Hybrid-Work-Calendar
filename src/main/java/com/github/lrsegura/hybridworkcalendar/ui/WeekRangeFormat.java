package com.github.lrsegura.hybridworkcalendar.ui;

import java.time.LocalDate;

import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * English description of a Sunday-to-Saturday week, for example {@code Dec 13 – Dec 19, 2026}.
 * {@link Messages#weekRange} gives it in another language.
 */
final class WeekRangeFormat {

    private WeekRangeFormat() {
    }

    /**
     * Formats the week starting on the given Sunday, in English.
     *
     * @param weekStart the Sunday that identifies the week
     * @return the range from Sunday to Saturday; the year is shown once unless the week spans two years
     * @throws NullPointerException     if {@code weekStart} is null
     * @throws IllegalArgumentException if {@code weekStart} is not a Sunday
     */
    static String format(LocalDate weekStart) {
        return Messages.english().weekRange(weekStart);
    }
}
