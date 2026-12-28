package com.github.lrsegura.hybridworkcalendar.domain;

import java.time.Clock;
import java.time.LocalDate;

/** Planning horizons for tests. */
public final class Horizons {

    /** No date is past: for tests of something else than the current date. */
    public static final PlanningHorizon EVERYTHING = new PlanningHorizon(LocalDate.MIN);

    private Horizons() {
    }

    public static PlanningHorizon asOf(String date) {
        return new PlanningHorizon(LocalDate.parse(date));
    }

    /**
     * The work mode a date must show, written out here on its own: none on a weekend, before the
     * current date, before the reference, or without a hybrid cycle.
     */
    public static WorkMode expectedMode(LocalDate date, WorkSchedule schedule, LocalDate today) {
        boolean weekend = date.getDayOfWeek().getValue() >= 6;
        return schedule == null || !schedule.isHybrid() || weekend || date.isBefore(today)
                || date.isBefore(schedule.getReferenceWeekStart()) ? null : schedule.getWorkMode(date);
    }

    public static LocalDate later(LocalDate one, LocalDate other) {
        return one.isBefore(other) ? other : one;
    }

    /** The horizon of a window with a clock. */
    public static PlanningHorizon asOf(Clock clock) {
        return new PlanningHorizon(LocalDate.now(clock));
    }
}
