package com.github.lrsegura.hybridworkcalendar.domain;

/**
 * Kind of recurring hybrid schedule. It is not a {@link WorkMode}: the type says how a schedule
 * repeats, the work mode says whether a given date is remote or on-site.
 *
 * <p>The constant names are saved in the configuration file: renaming one makes saved schedules
 * of that type unreadable.
 */
public enum ScheduleType {

    /** A block of on-site weeks followed by a block of remote weeks, with configurable counts. */
    WEEKLY,

    /**
     * One on-site working day in a reference week, followed by three fully remote weeks: the same
     * weekday is on-site again every four weeks (every 28 days).
     */
    SINGLE_DAY_EVERY_FOUR_WEEKS
}
