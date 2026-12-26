package com.github.lrsegura.hybridworkcalendar.export;

/** What an iCalendar export (RF-15, RF-17) can include; a {@link WorkdayFilter} narrows the work schedule. */
public enum EventCategory {

    /** The workdays of the active schedule. */
    WORK_SCHEDULE,

    /** The vacation days spent, never the weekends or holidays between them. */
    VACATION,

    /** The registered holidays, on weekends too. */
    HOLIDAYS
}
