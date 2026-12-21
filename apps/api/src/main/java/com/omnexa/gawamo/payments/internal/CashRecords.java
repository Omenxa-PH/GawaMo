package com.omnexa.gawamo.payments.internal;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.omnexa.gawamo.booking.api.CashBookings;
import com.omnexa.gawamo.payments.api.CashDisputes;
import com.omnexa.gawamo.payments.api.CashReconciliation;
import com.omnexa.gawamo.shared.web.Failure;

@Service
class CashRecords implements CashReconciliation, CashDisputes {
    enum Status { CASH_DUE, CASH_REPORTED, CASH_CONFIRMED, CASH_DISPUTED, CASH_VOID }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record View(UUID bookingId, Status status, long expectedCentavos, String currency, long version,
                Long reportedCentavos, Instant reportedAt, Instant confirmedAt) {}

    private final JdbcTemplate db;
    private final CashBookings bookings;

    CashRecords(JdbcTemplate db, CashBookings bookings) { this.db=db; this.bookings=bookings; }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public View read(UUID actor, UUID booking) {
        var snapshot=bookings.snapshot(booking,false).filter(value -> value.participant(actor) && value.cashEligible())
                .orElseThrow(Failure::missing);
        var row=find(booking,false).orElseThrow(CashRecords::pending);
        if (snapshot.status()==CashBookings.Status.CANCELLED && row.status()==Status.CASH_DUE) throw pending();
        checkPrice(snapshot,row);
        return row;
    }

    @Transactional
    public void reconcile(UUID booking) {
        bookings.snapshot(booking,true).filter(CashBookings.Snapshot::cashEligible)
                .ifPresent(snapshot -> ensure(booking,snapshot));
    }

    @Transactional
    public View report(UUID actor, UUID booking, long expectedVersion, long amountCentavos) {
        var snapshot=commandBooking(actor,booking);
        if (!actor.equals(snapshot.provider())) throw Failure.forbidden();
        if (snapshot.held() || !reportable(snapshot.status())) throw Failure.conflict();
        if (amountCentavos!=snapshot.priceCentavos()) throw new Failure(409,"CASH_AMOUNT_MISMATCH");
        var row=ensure(booking,snapshot);
        Failure.version(expectedVersion,row.version());
        if (row.status()!=Status.CASH_DUE) throw Failure.conflict();
        int changed=db.update("""
                UPDATE payments.cash_records SET status='CASH_REPORTED',version=version+1,
                    reported_centavos=?,reported_by=?,reported_at=statement_timestamp()
                WHERE booking_id=? AND version=?
                """,amountCentavos,actor,booking,expectedVersion);
        return acknowledge(changed,row,Status.CASH_REPORTED,actor);
    }

    @Transactional
    public View confirm(UUID actor, UUID booking, long expectedVersion) {
        var snapshot=commandBooking(actor,booking);
        if (!actor.equals(snapshot.customer())) throw Failure.forbidden();
        if (snapshot.held() || snapshot.status()!=CashBookings.Status.COMPLETED) throw Failure.conflict();
        var row=ensure(booking,snapshot);
        Failure.version(expectedVersion,row.version());
        if (row.status()!=Status.CASH_REPORTED || row.reportedCentavos()==null || row.reportedCentavos()!=snapshot.priceCentavos())
            throw Failure.conflict();
        int changed=db.update("""
                UPDATE payments.cash_records SET status='CASH_CONFIRMED',version=version+1,
                    confirmed_by=?,confirmed_at=statement_timestamp()
                WHERE booking_id=? AND version=?
                """,actor,booking,expectedVersion);
        return acknowledge(changed,row,Status.CASH_CONFIRMED,actor);
    }

    @Transactional
    public UUID dispute(UUID actor, UUID booking, long expectedVersion, Supplier<UUID> openCaseAndHold) {
        var snapshot=commandBooking(actor,booking);
        if (snapshot.held() || !reportable(snapshot.status())) throw Failure.conflict();
        var row=ensure(booking,snapshot);
        Failure.version(expectedVersion,row.version());
        if (row.status()!=Status.CASH_REPORTED && row.status()!=Status.CASH_CONFIRMED) throw Failure.conflict();
        UUID caseId=openCaseAndHold.get();
        if (caseId==null || !bookings.snapshot(booking,false).orElseThrow().held())
            throw new IllegalStateException("A cash dispute requires a case and a booking hold");
        int changed=db.update("UPDATE payments.cash_records SET status='CASH_DISPUTED',version=version+1 WHERE booking_id=? AND version=?",
                booking,expectedVersion);
        acknowledge(changed,row,Status.CASH_DISPUTED,actor);
        return caseId;
    }

    private CashBookings.Snapshot commandBooking(UUID actor, UUID booking) {
        return bookings.snapshot(booking,true).filter(value -> value.participant(actor)).orElseThrow(Failure::missing);
    }

    private static boolean reportable(CashBookings.Status status) {
        return status==CashBookings.Status.COMPLETION_REQUESTED || status==CashBookings.Status.COMPLETED;
    }

    private View acknowledge(int changed, View row, Status status, UUID actor) {
        if (changed!=1) throw new Failure(409,"STALE_VERSION");
        append(row.bookingId(),row.version()+1,status,actor);
        return find(row.bookingId(),false).orElseThrow();
    }

    private View ensure(UUID booking, CashBookings.Snapshot snapshot) {
        boolean cancelled=snapshot.status()==CashBookings.Status.CANCELLED;
        var record=find(booking,true);
        if (record.isEmpty()) {
            var status=cancelled?Status.CASH_VOID:Status.CASH_DUE;
            db.update("INSERT INTO payments.cash_records(booking_id,expected_centavos,currency,status) VALUES(?,?,?,?)",
                    booking,snapshot.priceCentavos(),snapshot.currency(),status.name());
            append(booking,0,status,null);
        } else {
            var row=record.get();
            checkPrice(snapshot,row);
            if (!cancelled || row.status()!=Status.CASH_DUE) return row;
            db.update("UPDATE payments.cash_records SET status='CASH_VOID',version=version+1 WHERE booking_id=?",booking);
            append(booking,row.version()+1,Status.CASH_VOID,null);
        }
        return find(booking,false).orElseThrow();
    }

    private Optional<View> find(UUID booking, boolean lock) {
        return db.query("""
                SELECT status,expected_centavos,currency,version,reported_centavos,reported_at,confirmed_at
                FROM payments.cash_records WHERE booking_id=?
                """+(lock?" FOR UPDATE":""),(row,index) -> new View(booking,Status.valueOf(row.getString("status")),
                row.getLong("expected_centavos"),row.getString("currency"),row.getLong("version"),
                row.getObject("reported_centavos",Long.class),instant(row.getTimestamp("reported_at")),
                instant(row.getTimestamp("confirmed_at"))),booking).stream().findFirst();
    }

    private void append(UUID booking, long version, Status status, UUID actor) {
        db.update("INSERT INTO payments.cash_history(booking_id,version,status,actor_user_id) VALUES(?,?,?,?)",
                booking,version,status.name(),actor);
    }

    private static void checkPrice(CashBookings.Snapshot snapshot, View row) {
        if (row.expectedCentavos()!=snapshot.priceCentavos() || !row.currency().equals(snapshot.currency()))
            throw Failure.conflict();
    }

    private static Instant instant(Timestamp timestamp) { return timestamp==null?null:timestamp.toInstant(); }
    private static Failure pending() { return new Failure(503,"CASH_RECORD_PENDING"); }
}