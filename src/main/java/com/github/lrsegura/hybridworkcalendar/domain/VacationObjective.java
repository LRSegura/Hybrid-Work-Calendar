package com.github.lrsegura.hybridworkcalendar.domain;

/** What a {@link VacationSearch} looks for first. */
public enum VacationObjective {

    /** The most consecutive days without work, non-working days next to the vacation included. */
    CONTINUOUS_DAYS_OFF,

    /** The most public holidays from Monday to Friday, never company days off, during the vacation. */
    WEEKDAY_HOLIDAYS,

    /** The most vacation days that the schedule has on-site; it needs an active hybrid schedule that covers them. */
    ON_SITE_DAYS
}
