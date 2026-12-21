package com.omnexa.gawamo.messaging.internal;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import com.omnexa.gawamo.shared.Publication;

@Service
class Outbox implements Publication {
    private final JdbcTemplate db;
    Outbox(JdbcTemplate db) { this.db=db; }

    @Transactional(propagation=Propagation.MANDATORY)
    public void append(String type, UUID aggregate) {
        String key = switch (type) {
            case "VERIFY_EMAIL","RESET_PASSWORD" -> "tokenId";
            case "ProviderApplicationSubmitted","ProviderDecisionRecorded" -> "applicationId";
                case "BookingRequested","BookingConfirmed","BookingDeclined","BookingCancelled","BookingExpired",
                    "BookingStarted","BookingCompletionRequested","BookingCompleted" -> "bookingId";
            case "QuoteSubmitted","QuoteAccepted","QuoteWithdrawn","QuoteExpired","QuoteRejected" -> "quoteId";
            case "JobRequestOpened","JobRequestClosed","JobRequestExpired" -> "requestId";
            case "MessageSent" -> "messageId";
            default -> throw new IllegalArgumentException("Unsupported event");
        };
        db.update("""
                INSERT INTO messaging.outbox(event_id,event_type,aggregate_id,payload_json)
                VALUES(?,?,?,jsonb_build_object(?::text,?::uuid))
                """,UUID.randomUUID(),type,aggregate,key,aggregate);
    }
}
