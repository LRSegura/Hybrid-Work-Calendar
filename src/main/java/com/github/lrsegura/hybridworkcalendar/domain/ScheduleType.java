package com.github.lrsegura.hybridworkcalendar.domain;

/**
 * Kind of work schedule: a recurring hybrid cycle, or the same work mode every day (RF-18). It is
 * not a {@link WorkMode}: the type says how a schedule repeats, the work mode says whether a given
 * date is remote or on-site.
 *
 * <p>The constant names are saved in the configuration file: renaming one makes saved schedules
 * of that type unreadable.
 */
public enum ScheduleType {

    /** A block of on-site weeks followed by a block of remote weeks, with configurable counts. */
    WEEKLY(true),

    /**
     * One on-site working day in a reference week, followed by three fully remote weeks: the same
     * weekday is on-site again every four weeks (every 28 days).
     */
    SINGLE_DAY_EVERY_FOUR_WEEKS(true),

    /** Every day is on-site: no reference, week counts or on-site day. */
    FULLY_ON_SITE(false),

    /** Every day is remote: no reference, week counts or on-site day. */
    FULLY_REMOTE(false);

    private final boolean hybrid;

    ScheduleType(boolean hybrid) {
        this.hybrid = hybrid;
    }

    /**
     * Whether this type is a hybrid cycle, which repeats from a reference week. The other types
     * have no reference, and nothing about them depends on the date.
     */
    public boolean isHybrid() {
        return hybrid;
    }
}
