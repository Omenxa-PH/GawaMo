package com.omnexa.gawamo.booking.internal;

import java.time.*;
import java.time.temporal.ChronoUnit;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import com.omnexa.gawamo.shared.web.Failure;
import static com.omnexa.gawamo.shared.web.Failure.check;

@Component
final class BookingPolicy {
    static final ZoneId MANILA=ZoneId.of("Asia/Manila");
    final Duration lead, horizon, pendingTtl, requestTtl, quoteTtl;
    private final Clock clock;

    BookingPolicy(Clock clock, Environment env) {
        this.clock=clock;
        lead=duration(env,"lead","PT2H");
        horizon=duration(env,"horizon","P30D");
        pendingTtl=duration(env,"pending-ttl","PT24H");
        requestTtl=duration(env,"request-ttl","PT72H");
        quoteTtl=duration(env,"quote-ttl","PT24H");
        if (lead.compareTo(horizon)>=0) throw new IllegalArgumentException("Invalid booking horizon");
    }

    private static Duration duration(Environment env,String name,String fallback) {
        Duration value=Duration.parse(env.getProperty("app.booking."+name,fallback));
        if (value.isNegative() || value.isZero()) throw new IllegalArgumentException("Invalid booking "+name);
        return value;
    }

    Instant now() { return clock.instant().truncatedTo(ChronoUnit.MICROS); }

    static Instant utc(String value) {
        check(value!=null && value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-5][0-9](\\.[0-9]{1,6})?Z"));
        try { return OffsetDateTime.parse(value).toInstant(); }
        catch (DateTimeException e) { throw Failure.invalid(); }
    }

    static Instant expires(Instant now,Duration ttl,Instant cap) {
        Instant end=now.plus(ttl);
        return cap.isBefore(end) ? cap : end;
    }

    boolean inWindow(Instant now, Instant start) {
        return !start.isBefore(now.plus(lead)) && !start.isAfter(now.plus(horizon));
    }

    static boolean validInterval(Instant start,Instant end) {
        var local=start.atZone(MANILA);
        return start.isBefore(end) && local.toLocalDate().equals(end.atZone(MANILA).toLocalDate())
                && local.getMinute()%30==0 && local.getSecond()==0 && start.getNano()==0 && end.getNano()==0
                && Duration.between(start,end).getSeconds()%900==0;
    }

    static Failure unavailableSlot() { return new Failure(409,"SLOT_UNAVAILABLE"); }
}
