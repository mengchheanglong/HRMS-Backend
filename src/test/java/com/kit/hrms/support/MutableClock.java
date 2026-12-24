package com.kit.hrms.support;

import com.kit.hrms.config.ClockConfig;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

/** A clock that tests set and move. It starts at the fixture time: 10:00 on 23 December 2026 in Phnom Penh, a Wednesday. */
public class MutableClock extends Clock {

    public static final Instant START = Instant.parse("2026-12-23T03:00:00Z");

    private volatile Instant now = START;

    public void reset() {
        now = START;
    }

    public void set(Instant instant) {
        now = instant;
    }

    public void advance(Duration duration) {
        now = now.plus(duration);
    }

    @Override
    public Instant instant() {
        return now;
    }

    @Override
    public ZoneId getZone() {
        return ClockConfig.HR_ZONE;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return Clock.fixed(now, zone);
    }
}
