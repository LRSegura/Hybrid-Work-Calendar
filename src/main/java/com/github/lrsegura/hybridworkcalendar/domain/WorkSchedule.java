package com.github.lrsegura.hybridworkcalendar.domain;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.Objects;

/**
 * Immutable hybrid work cycle: a block of on-site weeks followed by a block of remote weeks,
 * repeated indefinitely towards the past and the future.
 *
 * <p>Calendar weeks run from Sunday to Saturday. The reference is the Sunday of the first
 * on-site week of a cycle. Every date is classified by the week it belongs to; deciding that
 * weekends carry no work color is a presentation concern.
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

    private final LocalDate referenceWeekStart;
    private final int remoteWeeks;
    private final int onSiteWeeks;

    /**
     * Creates a validated work schedule.
     *
     * @param referenceWeekStart Sunday of the first on-site week of a cycle
     * @param remoteWeeks        number of consecutive remote weeks, from 1 to 52
     * @param onSiteWeeks        number of consecutive on-site weeks, from 1 to 52
     * @throws NullPointerException     if {@code referenceWeekStart} is null
     * @throws IllegalArgumentException if the reference is not a Sunday or a week count is out of range
     */
    public WorkSchedule(LocalDate referenceWeekStart, int remoteWeeks, int onSiteWeeks) {
        Objects.requireNonNull(referenceWeekStart, "Reference week start must not be null.");
        if (referenceWeekStart.getDayOfWeek() != WEEK_START) {
            throw new IllegalArgumentException(
                    "Reference week start must be a Sunday, but was " + referenceWeekStart
                            + " (" + referenceWeekStart.getDayOfWeek() + ").");
        }
        this.referenceWeekStart = referenceWeekStart;
        this.remoteWeeks = requireValidWeekCount(remoteWeeks, "Remote weeks");
        this.onSiteWeeks = requireValidWeekCount(onSiteWeeks, "On-site weeks");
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
     * Classifies a date according to the week it belongs to.
     *
     * @param date any date, before or after the reference
     * @return the work mode of the date's week
     * @throws NullPointerException if {@code date} is null
     */
    public WorkMode getWorkMode(LocalDate date) {
        LocalDate weekStart = weekStartOf(date);
        long weeksFromReference = ChronoUnit.WEEKS.between(referenceWeekStart, weekStart);
        long cycleLength = (long) onSiteWeeks + remoteWeeks;
        // floorMod keeps the position in [0, cycleLength) for weeks before the reference,
        // where the offset is negative and % would yield a negative remainder.
        long position = Math.floorMod(weeksFromReference, cycleLength);
        return position < onSiteWeeks ? WorkMode.ON_SITE : WorkMode.REMOTE;
    }

    public LocalDate getReferenceWeekStart() {
        return referenceWeekStart;
    }

    public int getRemoteWeeks() {
        return remoteWeeks;
    }

    public int getOnSiteWeeks() {
        return onSiteWeeks;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof WorkSchedule that)) {
            return false;
        }
        return remoteWeeks == that.remoteWeeks
                && onSiteWeeks == that.onSiteWeeks
                && referenceWeekStart.equals(that.referenceWeekStart);
    }

    @Override
    public int hashCode() {
        return Objects.hash(referenceWeekStart, remoteWeeks, onSiteWeeks);
    }

    @Override
    public String toString() {
        return "WorkSchedule[referenceWeekStart=" + referenceWeekStart
                + ", remoteWeeks=" + remoteWeeks
                + ", onSiteWeeks=" + onSiteWeeks + "]";
    }

    private static int requireValidWeekCount(int weeks, String fieldName) {
        if (weeks < MIN_WEEKS || weeks > MAX_WEEKS) {
            throw new IllegalArgumentException(
                    fieldName + " must be between " + MIN_WEEKS + " and " + MAX_WEEKS + ", but was " + weeks + ".");
        }
        return weeks;
    }
}
