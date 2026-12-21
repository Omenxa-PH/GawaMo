package com.omnexa.gawamo.trust.internal;

import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import com.omnexa.gawamo.booking.api.TrustBookings;
import com.omnexa.gawamo.shared.Audit;
import com.omnexa.gawamo.shared.web.Failure;
import com.omnexa.gawamo.shared.web.Page;
import com.omnexa.gawamo.trust.api.ReviewProjection.Review;
import static com.omnexa.gawamo.shared.web.Failure.*;

@Service
class Reviews {
    enum Visibility { VISIBLE, HIDDEN }
    record Submit(Integer rating,String comment) {}
    record Moderate(Long expectedVersion,String reason) {}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record ModerationView(@JsonUnwrapped Review review,Visibility visibility,String moderationReason,long version) {}
    private static final String MODERATION_SELECT="""
        SELECT id,provider_id,rating,comment,created_at,visibility,moderation_reason,version FROM trust.reviews
        """;
    private static final RowMapper<ModerationView> MODERATION=(row,index) -> new ModerationView(ReviewLookup.REVIEW.mapRow(row,index),
        Visibility.valueOf(row.getString("visibility")),row.getString("moderation_reason"),row.getLong("version"));
    private final JdbcTemplate db;
    private final TrustBookings bookings;
    private final Audit audit;

    Reviews(JdbcTemplate db,TrustBookings bookings,Audit audit) { this.db=db; this.bookings=bookings; this.audit=audit; }

    UUID create(UUID actor,UUID booking,Submit input) {
        var current=bookings.caseBooking(booking,true);
        if (!current.participant(actor)) throw missing();
        if (!current.customer().equals(actor)) throw forbidden();
        if (!"COMPLETED".equals(current.status()) || current.held()) throw conflict();
        check(input.rating()!=null && input.rating()>=1 && input.rating()<=5);
        return db.query("""
                INSERT INTO trust.reviews(booking_id,customer_user_id,provider_id,rating,comment) VALUES(?,?,?,?,?)
                ON CONFLICT(booking_id) DO NOTHING RETURNING id
                """,(row,index) -> row.getObject("id",UUID.class),booking,actor,current.providerId(),input.rating(),
                optional(input.comment(),1000)).stream().findFirst().orElseThrow(Failure::conflict);
    }

    Review receipt(UUID actor,UUID booking,UUID id) {
        return db.query(ReviewLookup.SELECT+" WHERE id=? AND booking_id=? AND customer_user_id=?",ReviewLookup.REVIEW,id,booking,actor)
                .stream().findFirst().orElseThrow(Failure::missing);
    }

    Page<ModerationView> moderation(Visibility visibility,String cursor,int limit) {
        return visibility==null?Page.query(db,MODERATION_SELECT,MODERATION,cursor,limit)
                :Page.query(db,MODERATION_SELECT+" WHERE visibility=?",MODERATION,cursor,limit,visibility.name());
    }

    ModerationView moderate(UUID actor,UUID id,Moderate input,Visibility next) {
        UUID booking=db.query("SELECT booking_id FROM trust.reviews WHERE id=?",(row,index) -> row.getObject(1,UUID.class),id)
                .stream().findFirst().orElseThrow(Failure::missing);
        var snapshot=bookings.caseBooking(booking,true);
        var current=moderationView(id,true);
        version(input.expectedVersion(),current.version());
        if (snapshot.held() || current.visibility()==next) throw conflict();
        String reason=text(input.reason(),500);
        if (db.update("""
                UPDATE trust.reviews SET visibility=?,moderation_reason=?,version=version+1
                WHERE id=? AND version=?
                """,next.name(),reason,id,current.version())!=1) throw conflict();
        audit.record(actor,next==Visibility.HIDDEN?"REVIEW_HIDDEN":"REVIEW_RESTORED","REVIEW",id,reason);
        return moderationView(id,false);
    }

    private ModerationView moderationView(UUID id,boolean lock) {
        return db.query(MODERATION_SELECT+" WHERE id=?"+(lock?" FOR UPDATE":""),MODERATION,id)
                .stream().findFirst().orElseThrow(Failure::missing);
    }
}