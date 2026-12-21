package com.omnexa.gawamo.identity.internal;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import com.omnexa.gawamo.shared.web.Failure;
import static com.omnexa.gawamo.shared.security.Secrets.hash;

@Service
class Throttle {
    private final JdbcTemplate db;
    Throttle(JdbcTemplate db) { this.db = db; }

    // Commit the attempt independently even when the authentication transaction rolls back.
    @Transactional(propagation = Propagation.REQUIRES_NEW, noRollbackFor = Failure.class)
    public void hit(String scope, Object subject, int perMinute) {
        Integer hits = db.queryForObject("""
                INSERT INTO identity.rate_limits AS r(bucket,hits,expires_at)
                VALUES (?,1,now()+interval '1 minute')
                ON CONFLICT (bucket) DO UPDATE SET
                  hits=CASE WHEN r.expires_at<=now() THEN 1 ELSE r.hits+1 END,
                  expires_at=CASE WHEN r.expires_at<=now() THEN now()+interval '1 minute'
                    WHEN r.hits>=? THEN greatest(r.expires_at,now()+least(60,power(2,least(6,r.hits-?)))*interval '1 second')
                    ELSE r.expires_at END
                RETURNING hits
                """, Integer.class, hash(scope + ":" + subject), perMinute, perMinute);
        if (hits > perMinute) throw new Failure(429,"RATE_LIMITED");
    }
}
