package com.omnexa.gawamo.messaging.internal;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
class OutboxClaims {
    enum Queue { IDENTITY, NOTICES }
    record Claim(UUID id, UUID event, String type, UUID aggregate, Instant occurredAt, long version, int attempt) {}

    private final JdbcTemplate db;
    private final Clock clock;

    OutboxClaims(JdbcTemplate db, Clock clock) { this.db=db; this.clock=clock; }

    List<Claim> claim(Queue queue) {
        String types=switch (queue) {
            case IDENTITY -> "'VERIFY_EMAIL','RESET_PASSWORD'";
            case NOTICES -> """
                    'ProviderApplicationSubmitted','ProviderDecisionRecorded','BookingRequested','BookingConfirmed',
                    'BookingDeclined','BookingCancelled','BookingExpired','BookingStarted','BookingCompletionRequested',
                    'BookingCompleted','JobRequestOpened','JobRequestClosed',
                    'JobRequestExpired','QuoteSubmitted','QuoteAccepted','QuoteWithdrawn','QuoteRejected','QuoteExpired','MessageSent'
                    """;
        };
        Instant now=clock.instant();
        return db.query("""
                WITH picked AS (
                    SELECT id FROM messaging.outbox WHERE event_type IN (%s)
                    AND ((status='PENDING' AND next_attempt_at<=?) OR (status='PROCESSING' AND lease_until<=?))
                    ORDER BY next_attempt_at,id LIMIT 8 FOR UPDATE SKIP LOCKED
                )
                UPDATE messaging.outbox outbox SET status='PROCESSING',attempts=least(outbox.attempts+1,6),
                    lease_until=?,version=outbox.version+1,updated_at=? FROM picked WHERE outbox.id=picked.id
                RETURNING outbox.id,event_id,event_type,aggregate_id,created_at,outbox.version,attempts
                """.formatted(types),(row,index) -> new Claim(row.getObject("id",UUID.class),row.getObject("event_id",UUID.class),
                row.getString("event_type"),row.getObject("aggregate_id",UUID.class),row.getTimestamp("created_at").toInstant(),
                row.getLong("version"),row.getInt("attempts")),Timestamp.from(now),Timestamp.from(now),
                Timestamp.from(now.plusSeconds(60)),Timestamp.from(now));
    }

    boolean current(Claim claim) {
        return !db.queryForList("""
                SELECT id FROM messaging.outbox WHERE id=? AND version=? AND status='PROCESSING' AND lease_until>? FOR UPDATE
                """,UUID.class,claim.id,claim.version,Timestamp.from(clock.instant())).isEmpty();
    }

    void finish(Claim claim, boolean success) {
        Instant now=clock.instant();
        db.update("""
                UPDATE messaging.outbox SET status=?,lease_until=null,last_error_code=?,next_attempt_at=?,updated_at=?,version=version+1
                WHERE id=? AND version=? AND status='PROCESSING' AND lease_until>?
                """,success?"SENT":claim.attempt>=6?"DEAD":"PENDING",success?null:"DELIVERY_FAILED",
                Timestamp.from(success?now:now.plusSeconds(1L<<Math.min(6,claim.attempt))),Timestamp.from(now),
                claim.id,claim.version,Timestamp.from(now));
    }
}