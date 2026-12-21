package com.omnexa.gawamo.trust.internal;

import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.omnexa.gawamo.booking.api.TrustBookings;
import com.omnexa.gawamo.shared.Audit;
import com.omnexa.gawamo.shared.web.Failure;
import com.omnexa.gawamo.shared.web.Page;
import com.omnexa.gawamo.trust.api.CashDisputeTransaction;
import static com.omnexa.gawamo.shared.web.Failure.*;

@Service
class Disputes {
    enum Status { OPEN, IN_REVIEW, RESOLVED }
    record Open(String reason,String details) {}
    record CashOpen(Long expectedVersion,String reason,String details) {}
    record Start(Long expectedVersion) {}
    record Resolve(Long expectedVersion,String resolution) {}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record View(UUID id,UUID bookingId,String reason,String details,Status status,Instant createdAt,String resolution,long version) {}
    record BookingContext(String status,boolean holdFlag) {}
    record Detail(View dispute,BookingContext booking) {}

    private static final String SELECT="SELECT id,booking_id,reason,details,status,created_at,resolution,version FROM trust.disputes";
    private static final RowMapper<View> VIEW=(row,index) -> new View(row.getObject("id",UUID.class),
            row.getObject("booking_id",UUID.class),row.getString("reason"),row.getString("details"),Status.valueOf(row.getString("status")),
            row.getTimestamp("created_at").toInstant(),row.getString("resolution"),row.getLong("version"));
    private final JdbcTemplate db;
    private final TrustBookings bookings;
    private final CashDisputeTransaction cash;
    private final Audit audit;

    Disputes(JdbcTemplate db,TrustBookings bookings,CashDisputeTransaction cash,Audit audit) {
        this.db=db; this.bookings=bookings; this.cash=cash; this.audit=audit;
    }

    UUID open(UUID actor,UUID booking,Open input) {
        var snapshot=participant(actor,booking,true);
        return create(actor,booking,input,snapshot);
    }

    UUID openCash(UUID actor,UUID booking,CashOpen input) {
        check(input.expectedVersion()!=null && input.expectedVersion()>=0);
        return cash.open(actor,booking,input.expectedVersion(),
                () -> create(actor,booking,new Open(input.reason(),input.details()),participant(actor,booking,false)));
    }

    private UUID create(UUID actor,UUID booking,Open input,TrustBookings.Snapshot snapshot) {
        if (!snapshot.disputable() || snapshot.held()) throw conflict();
        UUID id=db.queryForObject("""
                INSERT INTO trust.disputes(booking_id,opened_by,reason,details) VALUES(?,?,?,?) RETURNING id
                """,UUID.class,booking,actor,text(input.reason(),500),text(input.details(),2000));
        bookings.hold(booking,actor,snapshot,true);
        return id;
    }

    View receipt(UUID actor,UUID booking,UUID id) {
        participant(actor,booking,false);
        return db.query(SELECT+" WHERE id=? AND booking_id=?",VIEW,id,booking).stream().findFirst().orElseThrow(Failure::missing);
    }

    Page<View> list(UUID actor,UUID booking,String cursor,int limit) {
        participant(actor,booking,false);
        return Page.query(db,SELECT+" WHERE booking_id=?",VIEW,cursor,limit,booking);
    }

    Page<View> queue(Status status,String cursor,int limit) {
        return status==null?Page.query(db,SELECT,VIEW,cursor,limit):Page.query(db,SELECT+" WHERE status=?",VIEW,cursor,limit,status.name());
    }

    View view(UUID id,boolean lock) {
        return db.query(SELECT+" WHERE id=?"+(lock?" FOR UPDATE":""),VIEW,id).stream().findFirst().orElseThrow(Failure::missing);
    }

    Detail detail(UUID actor,UUID id) {
        var dispute=view(id,false);
        var booking=bookings.caseBooking(dispute.bookingId(),false);
        audit.record(actor,"DISPUTE_READ","DISPUTE",id,null);
        return new Detail(dispute,new BookingContext(booking.status(),booking.held()));
    }

    View start(UUID actor,UUID id,Start input) {
        var current=view(id,true);
        version(input.expectedVersion(),current.version());
        if (current.status()!=Status.OPEN) throw conflict();
        db.update("UPDATE trust.disputes SET status='IN_REVIEW',assignee_user_id=?,version=version+1 WHERE id=? AND version=?",
                actor,id,current.version());
        audit.record(actor,"DISPUTE_REVIEW_STARTED","DISPUTE",id,null);
        return view(id,false);
    }

    UUID resolve(UUID actor,UUID id,Resolve input) {
        UUID booking=view(id,false).bookingId();
        var snapshot=bookings.caseBooking(booking,true);
        var current=view(id,true);
        version(input.expectedVersion(),current.version());
        if (current.status()!=Status.IN_REVIEW || !snapshot.held()) throw conflict();
        String resolution=text(input.resolution(),500);
        db.update("""
                UPDATE trust.disputes SET status='RESOLVED',resolution=?,resolved_at=statement_timestamp(),version=version+1
                WHERE id=? AND version=?
                """,resolution,id,current.version());
        bookings.hold(booking,actor,snapshot,false);
        audit.record(actor,"DISPUTE_RESOLVED","DISPUTE",id,resolution);
        return id;
    }

    private TrustBookings.Snapshot participant(UUID actor,UUID booking,boolean lock) {
        var snapshot=bookings.caseBooking(booking,lock);
        if (!snapshot.participant(actor)) throw missing();
        return snapshot;
    }
}