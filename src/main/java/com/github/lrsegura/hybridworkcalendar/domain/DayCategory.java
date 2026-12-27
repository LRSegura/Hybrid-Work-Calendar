package com.github.lrsegura.hybridworkcalendar.domain;

/** Why a registered date is not a working day. The two reasons are independent: a date may have both. */
public enum DayCategory {

    /** A public holiday: a {@link Holiday}. */
    PUBLIC_HOLIDAY,

    /** A day the company gives off: a {@link CompanyDayOff}. */
    COMPANY_DAY_OFF
}
