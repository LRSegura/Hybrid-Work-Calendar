package com.github.lrsegura.hybridworkcalendar.ui;

/**
 * What the calendars are used for (RF-17): choosing the work schedule, by whole weeks, or planning
 * a vacation, by dates. It is independent of the {@link CalendarView} and, like it, never saved.
 */
enum PlanningMode {
    WORK_SCHEDULE,
    VACATION_PLANNER
}
