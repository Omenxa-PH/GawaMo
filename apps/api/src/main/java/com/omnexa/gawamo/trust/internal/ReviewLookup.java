package com.omnexa.gawamo.trust.internal;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import com.omnexa.gawamo.shared.web.Page;
import com.omnexa.gawamo.trust.api.ReviewProjection;

@Service
class ReviewLookup implements ReviewProjection {
    static final String SELECT="SELECT id,provider_id,rating,comment,created_at FROM trust.reviews";
    static final RowMapper<Review> REVIEW=(row,index) -> new Review(row.getObject("id",UUID.class),row.getObject("provider_id",UUID.class),
            "Verified customer",row.getInt("rating"),row.getString("comment"),row.getTimestamp("created_at").toInstant());

    private final JdbcTemplate db;

    ReviewLookup(JdbcTemplate db) { this.db=db; }

    public Rating rating(UUID provider) {
        return db.queryForObject("SELECT count(*),avg(rating)::double precision FROM trust.reviews WHERE provider_id=? AND visibility='VISIBLE'",
                (row,index) -> new Rating(row.getInt(1),row.getObject(2,Double.class)),provider);
    }

    public Page<Review> visible(UUID provider,String cursor,int limit) {
        return Page.query(db,SELECT+" WHERE provider_id=? AND visibility='VISIBLE'",REVIEW,cursor,limit,provider);
    }

    public boolean submitted(UUID booking) {
        return Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT FROM trust.reviews WHERE booking_id=?)",Boolean.class,booking));
    }
}