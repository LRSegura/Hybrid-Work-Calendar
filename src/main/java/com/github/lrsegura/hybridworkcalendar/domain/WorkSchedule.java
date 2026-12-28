package com.github.lrsegura.hybridworkcalendar.domain;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.Objects;

/**
 * Immutable work schedule, valid indefinitely towards the past and the future. It is one of four
 * {@linkplain ScheduleType types}:
 *
 * <ul>
 *     <li>{@link ScheduleType#WEEKLY}: a block of on-site weeks followed by a block of remote
 *     weeks. Every date is classified by the week it belongs to.</li>
 *     <li>{@link ScheduleType#SINGLE_DAY_EVERY_FOUR_WEEKS}: one chosen working day of the
 *     reference week is on-site, every other date is remote, and the same weekday is on-site
 *     again every four weeks.</li>
 *     <li>{@link ScheduleType#FULLY_ON_SITE} and {@link ScheduleType#FULLY_REMOTE}: every date has
 *     the same work mode. They are {@linkplain #isHybrid() not hybrid}: there is no cycle, and so
 *     no reference.</li>
 * </ul>
 *
 * <p>Calendar weeks run from Sunday to Saturday. The reference is the Sunday of the first
 * on-site week of a weekly cycle, or of the week that holds the on-site day. Deciding that
 * weekends carry no work color is a presentation concern, and which dates are part of the plan,
 * from the reference and the current date on, is decided by {@link PlanningHorizon}: here every date has a
 * classification, before the reference too.
 *
 * <p>Each type has its own parameters: the reference is meaningful only for the hybrid types, the
 * week counts only for a weekly cycle and the on-site day only for a single-day schedule. Their
 * getters throw for the other types, so that a consumer cannot mistake one type for another.
 */
public final class WorkSchedule {

    /** First day of every calendar week. */
    public static final DayOfWeek WEEK_START = DayOfWeek.SUNDAY;

    /** Minimum number of weeks allowed in each block. */
    public static final int MIN_WEEKS = 1;

    /** Maximum number of weeks allowed in each block. */
    public static final int MAX_WEEKS = 52;

    /** Remote weeks of the initial pattern (3x1), used while no cycle is configured. */
    public static final int DEFAULT_REMOTE_WEEKS = 3;

    /** On-site weeks of the initial pattern (3x1), used while no cycle is configured. */
    public static final int DEFAULT_ON_SITE_WEEKS = 1;

    /** Weeks between two on-site days of a single-day schedule: a fixed 28-day recurrence. */
    public static final int SINGLE_DAY_RECURRENCE_WEEKS = 4;

    private static final WorkSchedule FULLY_ON_SITE = new WorkSchedule(ScheduleType.FULLY_ON_SITE);
    private static final WorkSchedule FULLY_REMOTE = new WorkSchedule(ScheduleType.FULLY_REMOTE);

    private final ScheduleType type;
    /** Hybrid types only; null for the others. */
    private final LocalDate referenceWeekStart;
    /** Weekly cycle only; zero for the other types. */
    private final int remoteWeeks;
    /** Weekly cycle only; zero for the other types. */
    private final int onSiteWeeks;
    /** Single-day schedule only; null for the other types. */
    private final DayOfWeek onSiteDay;

    /**
     * Creates a validated weekly cycle.
     *
     * @param referenceWeekStart Sunday of the first on-site week of a cycle
     * @param remoteWeeks        number of consecutive remote weeks, from 1 to 52
     * @param onSiteWeeks        number of consecutive on-site weeks, from 1 to 52
     * @throws NullPointerException     if {@code referenceWeekStart} is null
     * @throws IllegalArgumentException if the reference is not a Sunday or a week count is out of range
     */
    public WorkSchedule(LocalDate referenceWeekStart, int remoteWeeks, int onSiteWeeks) {
        this.type = ScheduleType.WEEKLY;
        this.referenceWeekStart = requireSunday(referenceWeekStart);
        this.remoteWeeks = requireValidWeekCount(remoteWeeks, "Remote weeks");
        this.onSiteWeeks = requireValidWeekCount(onSiteWeeks, "On-site weeks");
        this.onSiteDay = null;
    }

    private WorkSchedule(LocalDate referenceWeekStart, DayOfWeek onSiteDay) {
        this.type = ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS;
        this.referenceWeekStart = requireSunday(referenceWeekStart);
        this.remoteWeeks = 0;
        this.onSiteWeeks = 0;
        this.onSiteDay = requireWorkingDay(onSiteDay);
    }

    /** Creates a schedule without a cycle; only for the types that are not hybrid. */
    private WorkSchedule(ScheduleType type) {
        this.type = type;
        this.referenceWeekStart = null;
        this.remoteWeeks = 0;
        this.onSiteWeeks = 0;
        this.onSiteDay = null;
    }

    /**
     * Creates a validated single-day schedule: the given weekday of the reference week is on-site,
     * the other working days of that week and the next three weeks are remote, and the cycle
     * repeats every {@value #SINGLE_DAY_RECURRENCE_WEEKS} weeks.
     *
     * @param referenceWeekStart Sunday of the week that holds an on-site day
     * @param onSiteDay          the on-site weekday, from Monday to Friday
     * @return the schedule
     * @throws NullPointerException     if an argument is null
     * @throws IllegalArgumentException if the reference is not a Sunday or the day is Saturday or Sunday
     */
    public static WorkSchedule singleDayEveryFourWeeks(LocalDate referenceWeekStart, DayOfWeek onSiteDay) {
        return new WorkSchedule(referenceWeekStart, onSiteDay);
    }

    /** Returns the schedule in which every day is on-site. */
    public static WorkSchedule fullyOnSite() {
        return FULLY_ON_SITE;
    }

    /** Returns the schedule in which every day is remote. */
    public static WorkSchedule fullyRemote() {
        return FULLY_REMOTE;
    }

    /**
     * Returns the hybrid cycle of an applied schedule: the schedule itself if it is hybrid, or
     * null if there is no schedule or it is not hybrid. Whatever only makes sense with a cycle
     * (work-mode colors, on-site and remote measures, workday events) takes its cycle from here,
     * so that a schedule that is not hybrid is never treated as one.
     *
     * @param schedule the applied schedule, or null when there is none
     */
    public static WorkSchedule hybridCycleOf(WorkSchedule schedule) {
        return schedule != null && schedule.isHybrid() ? schedule : null;
    }

    /**
     * Returns the Sunday that starts the calendar week containing the given date.
     *
     * @param date any date
     * @return the same date if it is a Sunday, otherwise the previous Sunday
     * @throws NullPointerException if {@code date} is null
     */
    public static LocalDate weekStartOf(LocalDate date) {
        Objects.requireNonNull(date, "Date must not be null.");
        return date.with(TemporalAdjusters.previousOrSame(WEEK_START));
    }

    /**
     * Classifies a date. In a weekly cycle the date takes the mode of its week; in a single-day
     * schedule it is on-site only on the chosen weekday of a recurrence week, and remote
     * otherwise, weekends included. In a schedule that is not hybrid every date has its mode.
     *
     * @param date any date, before or after the reference
     * @return the work mode of the date
     * @throws NullPointerException if {@code date} is null
     */
    public WorkMode getWorkMode(LocalDate date) {
        Objects.requireNonNull(date, "Date must not be null.");
        return switch (type) {
            case WEEKLY -> weeklyWorkMode(weeksFromReference(date));
            case SINGLE_DAY_EVERY_FOUR_WEEKS -> singleDayWorkMode(weeksFromReference(date), date.getDayOfWeek());
            case FULLY_ON_SITE -> WorkMode.ON_SITE;
            case FULLY_REMOTE -> WorkMode.REMOTE;
        };
    }

    private long weeksFromReference(LocalDate date) {
        return ChronoUnit.WEEKS.between(referenceWeekStart, weekStartOf(date));
    }

    private WorkMode weeklyWorkMode(long weeksFromReference) {
        long cycleLength = (long) onSiteWeeks + remoteWeeks;
        // floorMod keeps the position in [0, cycleLength) for weeks before the reference,
        // where the offset is negative and % would yield a negative remainder.
        long position = Math.floorMod(weeksFromReference, cycleLength);
        return position < onSiteWeeks ? WorkMode.ON_SITE : WorkMode.REMOTE;
    }

    private WorkMode singleDayWorkMode(long weeksFromReference, DayOfWeek dayOfWeek) {
        // As in the weekly cycle, floorMod also finds the recurrence weeks before the reference.
        // Whole weeks between Sundays, not calendar months: a month may hold two on-site days.
        boolean recurrenceWeek = Math.floorMod(weeksFromReference, SINGLE_DAY_RECURRENCE_WEEKS) == 0;
        return recurrenceWeek && dayOfWeek == onSiteDay ? WorkMode.ON_SITE : WorkMode.REMOTE;
    }

    public ScheduleType getType() {
        return type;
    }

    /** Whether this schedule is a hybrid cycle, with a reference week. */
    public boolean isHybrid() {
        return type.isHybrid();
    }

    /**
     * Returns the Sunday of the reference week of a hybrid cycle.
     *
     * @throws IllegalStateException if this schedule is not hybrid
     */
    public LocalDate getReferenceWeekStart() {
        if (!isHybrid()) {
            throw new IllegalStateException("A " + type + " schedule has no reference week.");
        }
        return referenceWeekStart;
    }

    /**
     * Returns the number of remote weeks of a weekly cycle.
     *
     * @throws IllegalStateException if this is not a weekly cycle
     */
    public int getRemoteWeeks() {
        requireType(ScheduleType.WEEKLY);
        return remoteWeeks;
    }

    /**
     * Returns the number of on-site weeks of a weekly cycle.
     *
     * @throws IllegalStateException if this is not a weekly cycle
     */
    public int getOnSiteWeeks() {
        requireType(ScheduleType.WEEKLY);
        return onSiteWeeks;
    }

    /**
     * Returns the on-site weekday of a single-day schedule, from Monday to Friday.
     *
     * @throws IllegalStateException if this is not a single-day schedule
     */
    public DayOfWeek getOnSiteDay() {
        requireType(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS);
        return onSiteDay;
    }

    /**
     * Returns the on-site date of the reference week of a single-day schedule.
     *
     * @throws IllegalStateException if this is not a single-day schedule
     */
    public LocalDate getReferenceOnSiteDate() {
        return referenceWeekStart.with(TemporalAdjusters.nextOrSame(getOnSiteDay()));
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof WorkSchedule that)) {
            return false;
        }
        return type == that.type
                && remoteWeeks == that.remoteWeeks
                && onSiteWeeks == that.onSiteWeeks
                && onSiteDay == that.onSiteDay
                && Objects.equals(referenceWeekStart, that.referenceWeekStart);
    }

    @Override
    public int hashCode() {
        return Objects.hash(type, referenceWeekStart, remoteWeeks, onSiteWeeks, onSiteDay);
    }

    @Override
    public String toString() {
        return switch (type) {
            case WEEKLY -> "WorkSchedule[type=" + type
                    + ", referenceWeekStart=" + referenceWeekStart
                    + ", remoteWeeks=" + remoteWeeks
                    + ", onSiteWeeks=" + onSiteWeeks + "]";
            case SINGLE_DAY_EVERY_FOUR_WEEKS -> "WorkSchedule[type=" + type
                    + ", referenceWeekStart=" + referenceWeekStart
                    + ", onSiteDay=" + onSiteDay + "]";
            case FULLY_ON_SITE, FULLY_REMOTE -> "WorkSchedule[type=" + type + "]";
        };
    }

    private void requireType(ScheduleType expected) {
        if (type != expected) {
            throw new IllegalStateException("This is a " + type + " schedule, not a " + expected + " one.");
        }
    }

    private static LocalDate requireSunday(LocalDate referenceWeekStart) {
        Objects.requireNonNull(referenceWeekStart, "Reference week start must not be null.");
        if (referenceWeekStart.getDayOfWeek() != WEEK_START) {
            throw new IllegalArgumentException(
                    "Reference week start must be a Sunday, but was " + referenceWeekStart
                            + " (" + referenceWeekStart.getDayOfWeek() + ").");
        }
        return referenceWeekStart;
    }

    private static DayOfWeek requireWorkingDay(DayOfWeek onSiteDay) {
        Objects.requireNonNull(onSiteDay, "On-site day must not be null.");
        if (onSiteDay == DayOfWeek.SATURDAY || onSiteDay == DayOfWeek.SUNDAY) {
            throw new IllegalArgumentException(
                    "On-site day must be a working day from Monday to Friday, but was " + onSiteDay + ".");
        }
        return onSiteDay;
    }

    private static int requireValidWeekCount(int weeks, String fieldName) {
        if (weeks < MIN_WEEKS || weeks > MAX_WEEKS) {
            throw new IllegalArgumentException(
                    fieldName + " must be between " + MIN_WEEKS + " and " + MAX_WEEKS + ", but was " + weeks + ".");
        }
        return weeks;
    }
}
