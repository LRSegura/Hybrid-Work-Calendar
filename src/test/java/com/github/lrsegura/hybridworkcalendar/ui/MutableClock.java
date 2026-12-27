package com.github.lrsegura.hybridworkcalendar.ui;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** A clock that a test moves; nothing waits for it. */
final class MutableClock extends Clock {

    private final ZoneId zone;
    private volatile Instant now;

    MutableClock(String localDateTime, ZoneId zone) {
        this.zone = zone;
        set(localDateTime);
    }

    void set(String localDateTime) {
        now = LocalDateTime.parse(localDateTime).atZone(zone).toInstant();
    }

    @Override
    public ZoneId getZone() {
        return zone;
    }

    @Override
    public Clock withZone(ZoneId other) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Instant instant() {
        return now;
    }
}
