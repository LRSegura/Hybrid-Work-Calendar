package com.github.lrsegura.hybridworkcalendar.export;

import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;

import java.util.Objects;

/** Which workdays an iCalendar export (RF-15) holds, by their work mode. */
public enum WorkdayFilter {

    /** On-site workdays only; the default. */
    ON_SITE_ONLY,

    /** Remote workdays only. */
    REMOTE_ONLY,

    /** Every workday, on-site and remote. */
    ON_SITE_AND_REMOTE;

    /** True if a workday of this work mode is exported. */
    public boolean includes(WorkMode mode) {
        Objects.requireNonNull(mode, "Work mode must not be null.");
        return switch (this) {
            case ON_SITE_ONLY -> mode == WorkMode.ON_SITE;
            case REMOTE_ONLY -> mode == WorkMode.REMOTE;
            case ON_SITE_AND_REMOTE -> true;
        };
    }
}
