package com.omnexa.gawamo.booking.internal;

import java.time.Instant;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import com.omnexa.gawamo.shared.Publication;
import static java.sql.Timestamp.from;
import static com.omnexa.gawamo.shared.web.Failure.conflict;

/** Call under the aggregate lock. Version zero is the initial insert. */
@Component
final class Transitions {
    private final JdbcTemplate db;
    private final Publication events;

    Transitions(JdbcTemplate db,Publication events) { this.db=db; this.events=events; }

    void booking(UUID id,String prior,String next,long version,UUID actor,String reason,Instant now) {
        if (prior!=null && db.update("""
                UPDATE booking.bookings SET status=?,version=?,expires_at=NULL,updated_at=?
                WHERE id=? AND status=? AND version=?
                """,next,version,from(now),id,prior,version-1)!=1) throw conflict();
        db.update("""
                INSERT INTO booking.booking_history(booking_id,from_status,to_status,version,actor_user_id,reason,occurred_at)
                VALUES(?,?,?,?,?,?,?)
                """,id,prior,next,version,actor,reason,from(now));
        events.append(switch (next) {
            case "PENDING" -> "BookingRequested";
            case "CONFIRMED" -> "BookingConfirmed";
            case "DECLINED" -> "BookingDeclined";
            case "CANCELLED" -> "BookingCancelled";
            case "EXPIRED" -> "BookingExpired";
            case "IN_PROGRESS" -> "BookingStarted";
            case "COMPLETION_REQUESTED" -> "BookingCompletionRequested";
            case "COMPLETED" -> "BookingCompleted";
            default -> throw conflict();
        },id);
    }

    void request(UUID id,String next,long version,UUID actor,String reason,UUID winner,Instant now) {
        boolean created=next.equals("OPEN");
        if (!created && db.update("""
                UPDATE booking.job_requests SET status=?,accepted_quote_id=?,version=?,updated_at=?
                WHERE id=? AND status='OPEN' AND version=?
                """,next,winner,version,from(now),id,version-1)!=1) throw conflict();
        db.update("""
                INSERT INTO booking.request_history(request_id,from_status,to_status,version,actor_user_id,reason,occurred_at)
                VALUES(?,?,?,?,?,?,?)
                """,id,created?null:"OPEN",next,version,actor,reason,from(now));
        // BOOKED is delivered via the winning QuoteAccepted and BookingConfirmed.
        if (winner==null) events.append(switch (next) {
            case "OPEN" -> "JobRequestOpened";
            case "CLOSED" -> "JobRequestClosed";
            case "EXPIRED" -> "JobRequestExpired";
            default -> throw conflict();
        },id);
    }

    void quote(UUID id,String next,long version,UUID actor,Instant now) {
        boolean created=next.equals("SUBMITTED");
        if (!created && db.update("""
                UPDATE booking.quotes SET status=?,version=?,updated_at=?
                WHERE id=? AND status='SUBMITTED' AND version=?
                """,next,version,from(now),id,version-1)!=1) throw conflict();
        db.update("""
                INSERT INTO booking.quote_history(quote_id,from_status,to_status,version,actor_user_id,occurred_at)
                VALUES(?,?,?,?,?,?)
                """,id,created?null:"SUBMITTED",next,version,actor,from(now));
        events.append(switch (next) {
            case "SUBMITTED" -> "QuoteSubmitted";
            case "ACCEPTED" -> "QuoteAccepted";
            case "WITHDRAWN" -> "QuoteWithdrawn";
            case "REJECTED" -> "QuoteRejected";
            case "EXPIRED" -> "QuoteExpired";
            default -> throw conflict();
        },id);
    }

    // The parent request serializes every child mutation, including expiry.
    void remaining(UUID request,Instant now,boolean expireAll,UUID rejectBy) {
        record Active(UUID id,long version,Instant deadline) {}
        var active=db.query("""
                SELECT id,version,expires_at FROM booking.quotes WHERE request_id=? AND status='SUBMITTED'
                ORDER BY id FOR UPDATE
                """,(r,n) -> new Active(r.getObject(1,UUID.class),r.getLong(2),r.getTimestamp(3).toInstant()),request);
        for (var q:active) {
            if (expireAll || !now.isBefore(q.deadline())) quote(q.id(),"EXPIRED",q.version()+1,null,now);
            else if (rejectBy!=null) quote(q.id(),"REJECTED",q.version()+1,rejectBy,now);
        }
    }
}
