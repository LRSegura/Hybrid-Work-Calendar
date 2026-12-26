package com.github.lrsegura.hybridworkcalendar.domain;

/** What a {@link VacationSearch} looks for first. */
public enum VacationObjective {

    /** The most consecutive days without work, weekends and holidays next to the vacation included. */
    CONTINUOUS_DAYS_OFF,

    /** The most registered holidays from Monday to Friday during the vacation. */
    WEEKDAY_HOLIDAYS,

    /** The most vacation days that the schedule has on-site; it needs an active hybrid schedule. */
    ON_SITE_DAYS
}
