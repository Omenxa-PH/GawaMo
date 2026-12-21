package com.omnexa.gawamo;

import java.time.*;

/** Real time until a scenario explicitly moves the application clock. */
final class ScenarioClock extends Clock {
    private volatile Clock current=Clock.systemUTC();

    void at(Instant now) { current=Clock.fixed(now,ZoneOffset.UTC); }
    void reset() { current=Clock.systemUTC(); }
    @Override public ZoneId getZone() { return current.getZone(); }
    @Override public Clock withZone(ZoneId zone) { return current.withZone(zone); }
    @Override public Instant instant() { return current.instant(); }
}
