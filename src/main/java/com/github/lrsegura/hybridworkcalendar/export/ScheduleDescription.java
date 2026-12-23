package com.github.lrsegura.hybridworkcalendar.export;

import java.time.DayOfWeek;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;

import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;

/**
 * The printed description of a schedule: what repeats, then its reference, in two lines of plain
 * ASCII English with ISO-8601 dates. It is formatted from the schedule alone, never from a label
 * of the window.
 */
final class ScheduleDescription {

    private static final int DAYS_PER_WEEK = 7;

    private ScheduleDescription() {
    }

    /**
     * Describes a schedule.
     *
     * @return the cycle line, then the reference line
     */
    static List<String> lines(WorkSchedule schedule) {
        return switch (schedule.getType()) {
            case WEEKLY -> List.of(
                    "Weekly cycle: " + countOf(schedule.getRemoteWeeks(), "remote week") + " + "
                            + countOf(schedule.getOnSiteWeeks(), "on-site week") + ", repeating",
                    "Reference: week starting Sunday " + schedule.getReferenceWeekStart()
                            + ", the first on-site week of the cycle");
            case SINGLE_DAY_EVERY_FOUR_WEEKS -> List.of(
                    "One on-site day every " + WorkSchedule.SINGLE_DAY_RECURRENCE_WEEKS + " weeks: "
                            + dayName(schedule.getOnSiteDay()) + "; every other working day is remote",
                    "Reference: on-site on " + dayName(schedule.getOnSiteDay()) + " "
                            + schedule.getReferenceOnSiteDate() + " (week starting Sunday "
                            + schedule.getReferenceWeekStart() + "), then every "
                            + WorkSchedule.SINGLE_DAY_RECURRENCE_WEEKS * DAYS_PER_WEEK + " days");
        };
    }

    private static String dayName(DayOfWeek day) {
        return day.getDisplayName(TextStyle.FULL, Locale.ENGLISH);
    }

    private static String countOf(int count, String unit) {
        return count + " " + unit + (count == 1 ? "" : "s");
    }
}
