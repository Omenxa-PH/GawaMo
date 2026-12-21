package com.omnexa.gawamo.booking.internal;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import com.omnexa.gawamo.booking.api.TrustBookings;
import com.omnexa.gawamo.providers.api.ProviderCatalog;
import com.omnexa.gawamo.shared.web.Failure;

@Service
@Transactional(propagation=Propagation.MANDATORY)
class TrustBookingLookup implements TrustBookings {
    private final JdbcTemplate db;
    private final ProviderCatalog providers;
    private final Clock clock;

    TrustBookingLookup(JdbcTemplate db,ProviderCatalog providers,Clock clock) {
        this.db=db; this.providers=providers; this.clock=clock;
    }

    public Snapshot caseBooking(UUID booking,boolean lock) {
        return db.query("SELECT customer_user_id,provider_id,status,hold_flag,version FROM booking.bookings WHERE id=?"
                +(lock?" FOR UPDATE":""),(row,index) -> {
            UUID provider=row.getObject("provider_id",UUID.class);
            return new Snapshot(row.getObject("customer_user_id",UUID.class),providers.account(provider,false),provider,
                    row.getString("status"),row.getBoolean("hold_flag"),row.getLong("version"));
        },booking).stream().findFirst().orElseThrow(Failure::missing);
    }

    public void hold(UUID booking,UUID actor,Snapshot current,boolean held) {
        if (!current.disputable() || current.held()==held) throw Failure.conflict();
        var now=Timestamp.from(clock.instant());
        if (db.update("""
                UPDATE booking.bookings SET hold_flag=?,version=version+1,updated_at=?
                WHERE id=? AND version=? AND status=? AND hold_flag=?
                """,held,now,booking,current.version(),current.status(),current.held())!=1) throw Failure.conflict();
        db.update("""
                INSERT INTO booking.booking_history(booking_id,from_status,to_status,actor_user_id,reason,occurred_at,version)
                VALUES(?,?,?,?,?,?,?)
                """,booking,current.status(),current.status(),actor,held?"Dispute hold placed":"Dispute hold cleared",now,current.version()+1);
    }
}