package com.omnexa.gawamo.messaging.internal;

import java.io.IOException;
import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import com.omnexa.gawamo.booking.api.CommunicationBookings;
import com.omnexa.gawamo.identity.api.CommunicationAccounts;
import com.omnexa.gawamo.providers.api.ApplicationNotices;

@Component
public class NoticeWorker {
    private record Target(UUID recipient, String resourceType, UUID resource, boolean email) {}

    private final JdbcTemplate db;
    private final TransactionTemplate tx;
    private final OutboxClaims outbox;
    private final LocalMailbox mailbox;
    private final CommunicationBookings bookings;
    private final ApplicationNotices applications;
    private final CommunicationAccounts accounts;
    private final Conversations conversations;

    NoticeWorker(JdbcTemplate db, TransactionTemplate tx, OutboxClaims outbox, LocalMailbox mailbox,
                 CommunicationBookings bookings, ApplicationNotices applications, CommunicationAccounts accounts,
                 Conversations conversations) {
        this.db=db; this.tx=tx; this.outbox=outbox; this.mailbox=mailbox; this.bookings=bookings;
        this.applications=applications; this.accounts=accounts; this.conversations=conversations;
    }

    @Scheduled(fixedDelay=2000,initialDelay=2000)
    void scheduled() { if (mailbox.noticesEnabled()) deliver(); }

    public void deliver() {
        for (var claim:outbox.claim(OutboxClaims.Queue.NOTICES)) {
            try {
                List<UUID> mail=tx.execute(ignored -> stage(claim));
                if (mail==null) continue;
                boolean success=true;
                for (UUID recipient:mail) success=capture(claim,recipient) && success;
                outbox.finish(claim,success);
            } catch (RuntimeException failure) {
                outbox.finish(claim,false);
            }
        }
    }

    private List<UUID> stage(OutboxClaims.Claim claim) {
        if (!outbox.current(claim)) return null;
        for (Target target:targets(claim)) {
            db.update("""
                    INSERT INTO messaging.notifications(user_id,type,resource_type,resource_id,event_id,created_at)
                    VALUES(?,?,?,?,?,?) ON CONFLICT(user_id,event_id,type) DO NOTHING
                    """,target.recipient,claim.type(),target.resourceType,target.resource,claim.event(),Timestamp.from(claim.occurredAt()));
            receipt(claim,"IN_APP",target.recipient,"SENT");
            if (target.email && mailbox.configured()) receipt(claim,"LOCAL_MAIL",target.recipient,"QUEUED");
        }
        if (!mailbox.configured()) return List.of();
        return db.queryForList("""
                SELECT recipient_ref FROM messaging.delivery_receipts
                WHERE event_id=? AND channel='LOCAL_MAIL' AND status<>'SENT' ORDER BY recipient_ref
                """,UUID.class,claim.event());
    }

    private boolean capture(OutboxClaims.Claim claim, UUID recipient) {
        if (!Boolean.TRUE.equals(tx.execute(ignored -> outbox.current(claim)))) return false;
        boolean transportFailed=false;
        boolean captured=false;
        try {
            var address=accounts.activeMail(recipient);
            if (address.isPresent()) {
                String subject=switch (claim.type()) {
                    case "BookingConfirmed" -> "GawaMo booking confirmed";
                    case "BookingCancelled" -> "GawaMo booking cancelled";
                    case "ProviderDecisionRecorded" -> "GawaMo provider decision available";
                    default -> throw new IllegalStateException("Unsupported mail notice");
                };
                mailbox.capture(claim.event()+"-"+recipient,address.get(),subject,"/notifications");
                captured=true;
            }
        } catch (IOException | RuntimeException failure) {
            transportFailed=true;
        }
        String status=captured?"SENT":"FAILED";
        transactionReceipt(claim,recipient,status);
        return !transportFailed;
    }

    private void transactionReceipt(OutboxClaims.Claim claim, UUID recipient, String status) {
        tx.executeWithoutResult(ignored -> {
            if (!outbox.current(claim)) return;
            db.update("""
                    UPDATE messaging.delivery_receipts SET status=?,attempts=?
                    WHERE event_id=? AND channel='LOCAL_MAIL' AND recipient_ref=? AND status<>'SENT'
                    """,status,claim.attempt(),claim.event(),recipient);
        });
    }

    private void receipt(OutboxClaims.Claim claim, String channel, UUID recipient, String status) {
        db.update("""
                INSERT INTO messaging.delivery_receipts(event_id,channel,recipient_ref,status,attempts) VALUES(?,?,?,?,?)
                ON CONFLICT(event_id,channel,recipient_ref) DO NOTHING
                """,claim.event(),channel,recipient,status,claim.attempt());
    }

    private List<Target> targets(OutboxClaims.Claim claim) {
        UUID aggregate=claim.aggregate();
        return switch (claim.type()) {
                case "BookingRequested","BookingConfirmed","BookingDeclined","BookingCancelled","BookingExpired",
                    "BookingStarted","BookingCompletionRequested","BookingCompleted" ->
                    bookings.booking(aggregate,false).map(parties -> {
                        boolean email=claim.type().equals("BookingConfirmed") || claim.type().equals("BookingCancelled");
                        Target customer=new Target(parties.customer(),"BOOKING",aggregate,email);
                        Target provider=new Target(parties.providerAccount(),"PROVIDER_BOOKING",aggregate,email);
                        return switch (claim.type()) {
                            case "BookingRequested","BookingCompleted" -> List.of(provider);
                            case "BookingDeclined","BookingStarted","BookingCompletionRequested" -> List.of(customer);
                            default -> List.of(customer,provider);
                        };
                    }).orElseGet(List::of);
            case "QuoteSubmitted","QuoteAccepted","QuoteWithdrawn","QuoteRejected","QuoteExpired" ->
                    bookings.quote(aggregate).map(quote -> {
                        Target customer=new Target(quote.customer(),"REQUEST",quote.request(),false);
                        Target provider=new Target(quote.providerAccount(),"PROVIDER_REQUEST",quote.request(),false);
                        return switch (claim.type()) {
                            case "QuoteSubmitted","QuoteWithdrawn" -> List.of(customer);
                            case "QuoteAccepted","QuoteRejected" -> List.of(provider);
                            default -> List.of(customer,provider);
                        };
                    }).orElseGet(List::of);
            case "JobRequestClosed","JobRequestExpired" -> bookings.requestOwner(aggregate)
                    .map(owner -> List.of(new Target(owner,"REQUEST",aggregate,false))).orElseGet(List::of);
            case "ProviderApplicationSubmitted","ProviderDecisionRecorded" -> applications.applicant(aggregate)
                    .map(owner -> List.of(new Target(owner,"APPLICATION",aggregate,claim.type().equals("ProviderDecisionRecorded"))))
                    .orElseGet(List::of);
            case "MessageSent" -> messageTarget(aggregate);
            case "JobRequestOpened" -> List.of();
            default -> throw new IllegalStateException("Unsupported notice event");
        };
    }

    private List<Target> messageTarget(UUID message) {
        var parties=db.query("""
                SELECT threads.id,messages.sender_user_id,threads.customer_user_id,threads.provider_user_id
                FROM messaging.messages messages JOIN messaging.conversations threads ON threads.id=messages.conversation_id
                WHERE messages.id=?
                """,(row,index) -> new UUID[]{row.getObject(1,UUID.class),row.getObject(2,UUID.class),
                row.getObject(3,UUID.class),row.getObject(4,UUID.class)},message).stream().findFirst();
        if (parties.isEmpty()) return List.of();
        var scope=parties.get();
        UUID other=scope[1].equals(scope[2])?scope[3]:scope[2];
        if (conversations.lockPair(Conversations.Pair.of(scope[1],other)).any()) return List.of();
        return List.of(new Target(other,"CONVERSATION",scope[0],false));
    }
}