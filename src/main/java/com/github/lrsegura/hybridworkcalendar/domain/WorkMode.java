package com.github.lrsegura.hybridworkcalendar.domain;

/**
 * Work modality of a date within a hybrid work schedule. In a weekly cycle every date of a week
 * shares the mode of its week; in a single-day schedule only the chosen weekday of a recurrence
 * week is on-site.
 */
public enum WorkMode {
    REMOTE,
    ON_SITE
}
