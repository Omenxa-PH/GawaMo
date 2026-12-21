package com.omnexa.gawamo.booking.internal;

import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import static java.sql.Timestamp.from;

@Component
final class Deadlines {
    static final class Due extends RuntimeException {
        final UUID id;
        final boolean direct;
        Due(UUID id,boolean direct,String code) { super(code); this.id=id; this.direct=direct; }
    }

    private final JdbcTemplate db;
    private final BookingPolicy policy;
    private final Transitions transitions;
    private final TransactionTemplate tx;
    private final boolean enabled;

    Deadlines(JdbcTemplate db,BookingPolicy policy,Transitions transitions,TransactionTemplate tx,
              @Value("${app.booking.worker-enabled:true}") boolean enabled) {
        this.db=db; this.policy=policy; this.transitions=transitions; this.tx=tx; this.enabled=enabled;
    }

    @Scheduled(fixedDelay=30000,initialDelay=30000)
    public void sweep() {
        if (!enabled) return;
        var now=from(policy.now());
        db.queryForList("""
                SELECT id FROM booking.bookings WHERE status='PENDING' AND expires_at<=?
                ORDER BY expires_at,id LIMIT 100
                """,UUID.class,now).forEach(id -> expire(id,true));
        db.queryForList("""
                SELECT id FROM booking.job_requests WHERE status='OPEN' AND expires_at<=?
                UNION SELECT request_id FROM booking.quotes WHERE status='SUBMITTED' AND expires_at<=?
                ORDER BY id LIMIT 100
                """,UUID.class,now,now).forEach(id -> expire(id,false));
    }

    void expire(UUID id,boolean direct) {
        tx.executeWithoutResult(ignored -> {
            if (direct) {
                var versions=db.queryForList("""
                        SELECT version FROM booking.bookings WHERE id=? AND status='PENDING' AND expires_at<=? FOR UPDATE
                        """,Long.class,id,from(policy.now()));
                for (long v:versions) transitions.booking(id,"PENDING","EXPIRED",v+1,null,null,policy.now());
            } else {
                record Deadline(long version, Instant expiry) {}
                var rows=db.query("""
                        SELECT version,expires_at FROM booking.job_requests WHERE id=? AND status='OPEN' FOR UPDATE
                        """,(r,n) -> new Deadline(r.getLong(1),r.getTimestamp(2).toInstant()),id);
                for (var row:rows) {
                    var now=policy.now();
                    boolean due=!now.isBefore(row.expiry());
                    if (due) transitions.request(id,"EXPIRED",row.version()+1,null,null,null,now);
                    transitions.remaining(id,now,due,null);
                }
            }
        });
    }
}
