package com.omnexa.gawamo.identity.internal;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.*;
import java.security.*;
import javax.crypto.spec.SecretKeySpec;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import com.eatthepath.otp.TimeBasedOneTimePasswordGenerator;
import com.omnexa.gawamo.identity.api.Actor;
import com.omnexa.gawamo.shared.Audit;
import com.omnexa.gawamo.shared.web.Failure;
import static com.omnexa.gawamo.shared.web.Failure.*;
import static java.nio.charset.StandardCharsets.US_ASCII;

@RestController
@RequestMapping("/api/v1/auth/admin-mfa")
class AdminMfa {
    record Challenge(UUID challengeId) {}
    record Answer(UUID challengeId, String code) {}

    private final Sessions sessions;
    private final JdbcTemplate db;
    private final Clock clock;
    private final AdminFactors factors;
    private final Throttle throttle;
    private final Audit audit;

    AdminMfa(Sessions sessions,JdbcTemplate db,Clock clock,AdminFactors factors,
             Throttle throttle,Audit audit) {
        this.sessions=sessions;
        this.db=db;
        this.clock=clock;
        this.factors=factors;
        this.throttle=throttle;
        this.audit=audit;
    }

    private Actor pending() {
        Actor actor=sessions.signedIn();
        if (!actor.admin() || !actor.emailVerified() || sessions.current().elevated()) throw forbidden();
        return actor;
    }

    @PostMapping("/challenge")
    @Transactional
    public Challenge challenge() {
        Actor actor=pending();
        throttle.hit("challenge",actor.id(),6);
        factors.requireAvailable(actor.id());
        UUID session=sessions.current().id();
        db.update("UPDATE identity.mfa_challenges SET consumed_at=now() WHERE session_id=? AND consumed_at IS NULL",session);
        UUID id=UUID.randomUUID();
        db.update("INSERT INTO identity.mfa_challenges(id,session_id,expires_at) VALUES(?,?,?)",
                id,session,Timestamp.from(clock.instant().plusSeconds(180)));
        return new Challenge(id);
    }

    static long verifyCode(byte[] secret, String code, Clock clock) {
        try {
            var now=clock.instant();
            String expected=new TimeBasedOneTimePasswordGenerator().generateOneTimePasswordString(
                    new SecretKeySpec(secret,"HmacSHA1"),now,Locale.ROOT);
            if (code==null || !code.matches("[0-9]{6}") ||
                !MessageDigest.isEqual(expected.getBytes(US_ASCII),code.getBytes(US_ASCII))) throw forbidden();
            return now.getEpochSecond()/30;
        } catch (InvalidKeyException failure) {
            throw unavailable();
        } finally {
            Arrays.fill(secret,(byte)0);
        }
    }

    @PostMapping("/verify")
    @Transactional(noRollbackFor=BadAnswer.class)
    public Actor verify(@RequestBody Answer answer,HttpServletResponse response) {
        Actor actor=pending();
        throttle.hit("mfa",actor.id(),5);
        if (db.update("""
                UPDATE identity.mfa_challenges SET consumed_at=now()
                WHERE id=? AND session_id=? AND consumed_at IS NULL AND expires_at>?
                """,answer.challengeId(),sessions.current().id(),Timestamp.from(clock.instant()))!=1) throw forbidden();
        long step;
        try {
            step=verifyCode(factors.open(actor.id(),true),answer.code(),clock);
            if (db.update("""
                    UPDATE identity.admin_factors SET last_step=?,version=version+1,updated_at=now()
                    WHERE user_id=? AND last_step<?
                    """,step,actor.id(),step)!=1) throw forbidden();
        } catch (Failure failure) {
            if (failure.status!=403) throw failure;
            audit.record(actor.id(),"MFA_DENIED","USER",actor.id(),null);
            throw new BadAnswer();
        }
        sessions.rotate(response,actor,true);
        audit.record(actor.id(),"MFA_VERIFIED","USER",actor.id(),null);
        return actor;
    }

    private static final class BadAnswer extends Failure {
        BadAnswer() { super(403,"FORBIDDEN"); }
    }
}
