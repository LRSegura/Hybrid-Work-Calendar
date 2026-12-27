package com.github.lrsegura.hybridworkcalendar.imports;

/** Why an event of a calendar offers no date to import. */
public enum SkipReason {

    /** The event, or this occurrence of it, was cancelled. */
    CANCELLED,

    /** It has a time of day, so it is not a whole day, not even from midnight to midnight. */
    TIMED,

    /** It has no start, or its start is not a date that exists in the supported years. */
    INVALID_START,

    /** Its end or duration is not one of whole days after the start. */
    INVALID_END,

    /** A line of the event cannot be read, or it repeats a property that it can have only once. */
    MALFORMED,

    /** It repeats by a rule that is not supported, or not valid, so its dates are not certain. */
    UNSUPPORTED_RECURRENCE,

    /** It repeats, but its start is not one of the dates of its rule, which leaves them undefined. */
    START_OUTSIDE_RULE,

    /** Its added or excluded dates are not whole days, or not valid. */
    UNSUPPORTED_EXCEPTION,

    /** One of its occurrences was changed in a way that is not supported, so its dates are not certain. */
    UNSUPPORTED_OVERRIDE,

    /** It changes one occurrence of an event that the calendar does not have. */
    MISSING_SERIES,

    /** Different events have the same identifier, so it is not certain which one is valid. */
    AMBIGUOUS
}
