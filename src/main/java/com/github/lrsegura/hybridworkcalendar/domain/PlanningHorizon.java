package com.github.lrsegura.hybridworkcalendar.domain;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * What can be planned as of a date (RF-25): that date and those after it. It is the only place that
 * compares dates with today, for the calendars, the selections, the navigation, the vacations, the
 * search and the exports, and it is immutable, so an operation keeps the date it started with. It
 * reads no clock.
 *
 * <p>A {@link WorkSchedule} classifies every date, before its reference too, and knows no current
 * date. This class decides which of those classifications are part of the plan: Monday to Friday,
 * from the later of the reference and the as-of date on. The reference itself never moves, so a
 * cycle saved long ago keeps its phase.
 *
 * @param asOf the current date when the horizon was captured; it can still be planned
 */
public record PlanningHorizon(LocalDate asOf) {

    /** The last month whose grid, and the month after it, {@link LocalDate} can hold. */
    private static final YearMonth LAST_MONTH = YearMonth.of(Year.MAX_VALUE - 1, 12);

    /** What a date is for planning, whatever its weekday. */
    public enum DayPhase {
        /** Before the as-of date. */
        PAST,
        /** Not past, and before the reference week of the active hybrid cycle. */
        BEFORE_CYCLE,
        /** Any other date, with a cycle or without one. */
        OPEN
    }

    /** Why a hybrid schedule cannot be applied as a new one. */
    public enum ReferenceProblem {
        /** No Monday to Friday of the reference week is left. */
        WEEK_PAST,
        /** The week has working days left, but the on-site day of a single-day schedule is not one of them. */
        ON_SITE_DAY_PAST
    }

    public PlanningHorizon {
        Objects.requireNonNull(asOf, "As-of date must not be null.");
    }

    /** Whether a date can be planned: the as-of date or a later one. */
    public boolean includes(LocalDate date) {
        return !Objects.requireNonNull(date, "Date must not be null.").isBefore(asOf);
    }

    /** The later of a date and the as-of date: where a period starts to be planned. */
    public LocalDate from(LocalDate date) {
        return includes(date) ? date : asOf;
    }

    // ---- Periods ---------------------------------------------------------------------------

    /** The earliest month that can be shown. */
    public YearMonth firstMonth() {
        return YearMonth.from(asOf);
    }

    public boolean includes(YearMonth month) {
        return !month.isBefore(firstMonth());
    }

    /** A month, or the earliest one that can be shown if the month is over. */
    public YearMonth clamp(YearMonth month) {
        return includes(month) ? month : firstMonth();
    }

    /**
     * The month some months after or before another, or empty if it cannot be shown.
     */
    public Optional<YearMonth> monthFrom(YearMonth month, int months) {
        return month.equals(LAST_MONTH) && months > 0 ? Optional.empty()
                : Optional.of(month.plusMonths(months)).filter(this::includes);
    }

    /**
     * The same month some years after or before, or empty if that year cannot be shown. The current
     * year can: a month of it that is over becomes the current one.
     */
    public Optional<YearMonth> yearFrom(YearMonth month, int years) {
        if (month.getYear() + (long) years > LAST_MONTH.getYear() || month.getYear() + (long) years < asOf.getYear()) {
            return Optional.empty();
        }
        return Optional.of(clamp(month.plusYears(years)));
    }

    // ---- Work cycle ------------------------------------------------------------------------

    /**
     * Whether a week can be the reference of a new cycle: a Monday to Friday of it is left. The
     * holidays do not matter, since they do not change a cycle.
     *
     * @param weekStart the Sunday of the week
     */
    public boolean isReferenceWeek(LocalDate weekStart) {
        return includes(weekStart.with(TemporalAdjusters.nextOrSame(DayOfWeek.FRIDAY)));
    }

    /** Whether the user can select the week of a date with that date, which must not be past itself. */
    public boolean canSelectWeekOf(LocalDate date) {
        return includes(date) && isReferenceWeek(WorkSchedule.weekStartOf(date));
    }

    /**
     * Returns why a schedule cannot be applied as a new one, or empty if it can; one without a
     * reference always can. It says nothing about a schedule that was applied before, which stays
     * valid however old its reference is.
     */
    public Optional<ReferenceProblem> problemOfNew(WorkSchedule schedule) {
        if (!schedule.isHybrid()) {
            return Optional.empty();
        }
        if (!isReferenceWeek(schedule.getReferenceWeekStart())) {
            return Optional.of(ReferenceProblem.WEEK_PAST);
        }
        return schedule.getType() == ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS
                && !includes(schedule.getReferenceOnSiteDate()) ? Optional.of(ReferenceProblem.ON_SITE_DAY_PAST)
                : Optional.empty();
    }

    /**
     * What a date is for planning.
     *
     * @param schedule the active schedule, or null
     */
    public DayPhase phaseOf(LocalDate date, WorkSchedule schedule) {
        if (!includes(date)) {
            return DayPhase.PAST;
        }
        WorkSchedule cycle = WorkSchedule.hybridCycleOf(schedule);
        return cycle != null && date.isBefore(cycle.getReferenceWeekStart()) ? DayPhase.BEFORE_CYCLE : DayPhase.OPEN;
    }

    /**
     * The work mode a schedule assigns to a date, or empty if it assigns none: the date is past, on
     * a weekend or before the reference, or there is no hybrid cycle. No assignment is not remote.
     *
     * @param schedule the active schedule, or null
     */
    public Optional<WorkMode> workModeOf(LocalDate date, WorkSchedule schedule) {
        WorkSchedule cycle = WorkSchedule.hybridCycleOf(schedule);
        return cycle == null || CalendarMonth.isWeekend(date) || phaseOf(date, cycle) != DayPhase.OPEN ? Optional.empty()
                : Optional.of(cycle.getWorkMode(date));
    }

    /** Whether a schedule assigns a work mode to a date of an interval, both ends included. */
    public boolean assignsBetween(LocalDate first, LocalDate last, WorkSchedule schedule) {
        WorkSchedule cycle = WorkSchedule.hybridCycleOf(schedule);
        if (cycle == null) {
            return false;
        }
        LocalDate start = from(first);
        LocalDate covered = start.isBefore(cycle.getReferenceWeekStart()) ? cycle.getReferenceWeekStart() : start;
        // After a weekend, at most two days long, every date up to Friday has a work mode.
        for (int days = 0; days <= 2 && !covered.plusDays(days).isAfter(last); days++) {
            if (!CalendarMonth.isWeekend(covered.plusDays(days))) {
                return true;
            }
        }
        return false;
    }

    /** Whether a schedule assigns a work mode to every one of some working days. */
    boolean assignsAll(List<LocalDate> workingDays, WorkSchedule schedule) {
        return workingDays.stream().allMatch(date -> workModeOf(date, schedule).isPresent());
    }
}
