package com.omnexa.gawamo.identity.internal;

import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import jakarta.servlet.http.*;
import org.springframework.core.env.Environment;
import org.springframework.http.ResponseCookie;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.omnexa.gawamo.identity.api.*;
import com.omnexa.gawamo.shared.web.Failure;
import static com.omnexa.gawamo.shared.security.Secrets.*;
import static com.omnexa.gawamo.shared.web.Failure.*;

@Service
class Sessions implements Access {
    private static final String COOKIE = "GAWAMO_SESSION";
    private static final String CACHE = Sessions.class.getName();
    private final JdbcTemplate db;
    private final HttpServletRequest request;
    private final Clock clock;
    private final boolean secure;
    private final Throttle throttle;
    private final AdminFactors factors;

    record Session(UUID id, UUID user, byte[] csrf, boolean elevated, Instant lastSeen, Instant expires) {}

    Sessions(JdbcTemplate db, HttpServletRequest request, Clock clock, Environment env, Throttle throttle, AdminFactors factors) {
        this.db = db;
        this.request = request;
        this.clock = clock;
        this.secure = env.getRequiredProperty("app.session-cookie-secure", Boolean.class);
        this.throttle = throttle;
        this.factors = factors;
    }

    Session current() {
        Session cached = (Session) request.getAttribute(CACHE);
        if (cached != null) return cached;
        Cookie[] cookies = request.getCookies();
        if (cookies == null) return null;
        var named = Arrays.stream(cookies).filter(c -> COOKIE.equals(c.getName())).toList();
        if (named.size() != 1 || named.getFirst().getValue().length() != 43) return null;
        var matches = db.query("""
                SELECT id,user_id,csrf_token_hash,mfa_verified_at,last_seen_at,expires_at FROM identity.sessions
                WHERE token_hash=? AND revoked_at IS NULL
                """, (r,n) -> new Session(r.getObject(1,UUID.class),r.getObject(2,UUID.class),r.getBytes(3),
                r.getTimestamp(4)!=null,r.getTimestamp(5).toInstant(),r.getTimestamp(6).toInstant()),
                hash(named.getFirst().getValue()));
        if (matches.isEmpty()) return null;
        Session session = matches.getFirst();
        Instant now = clock.instant();
        if (!session.expires().isAfter(now) || !session.lastSeen().plusSeconds(session.elevated()?900:1800).isAfter(now))
            return null;
        request.setAttribute(CACHE,session);
        return session;
    }

    void csrf(String supplied) {
        Session session = current();
        if (session == null || supplied == null || supplied.length()!=43
                || !MessageDigest.isEqual(session.csrf(),hash(supplied))) throw new Failure(403,"CSRF_INVALID");
    }

    @Transactional
    public String bootstrap(HttpServletResponse response) {
        Session session = current();
        String value = token();
        if (session == null) {
            issue(response,null,value,false);
        } else if (db.update("""
                UPDATE identity.sessions SET csrf_token_hash=?,updated_at=now(),version=version+1
                WHERE id=? AND revoked_at IS NULL
                """, hash(value),session.id()) != 1) throw unauthorized();
        return value;
    }

    Actor actor(UUID user) {
        var roles = db.queryForList("SELECT role FROM identity.user_roles WHERE user_id=? ORDER BY role",String.class,user);
        return db.query("""
                SELECT id,email_normalized,display_name,status,email_verified_at,version FROM identity.users
                WHERE id=? AND status<>'DISABLED'
                """, (r,n) -> new Actor(user,r.getString(2),r.getString(3),r.getString(4),roles,
                r.getTimestamp(5)!=null,r.getLong(6)),user).stream().findFirst().orElseThrow(Failure::unauthorized);
    }

    public Actor signedIn() {
        Session session = current();
        if (session == null || session.user() == null) throw unauthorized();
        Actor actor = actor(session.user());
        if (actor.admin() && !session.lastSeen().plusSeconds(900).isAfter(clock.instant())) throw unauthorized();
        if (db.update("""
                UPDATE identity.sessions SET last_seen_at=?,updated_at=now(),version=version+1
                WHERE id=? AND revoked_at IS NULL AND expires_at>?
                """,Timestamp.from(clock.instant()),session.id(),Timestamp.from(clock.instant())) != 1) throw unauthorized();
        return actor;
    }

    public Actor verified() {
        Actor actor = signedIn();
        if (!actor.emailVerified() || !"ACTIVE".equals(actor.status())) throw new Failure(403,"EMAIL_NOT_VERIFIED");
        if (actor.admin()) {
            if (!current().elevated()) throw forbidden();
            factors.requireAvailable(actor.id());
        }
        return actor;
    }

    public Actor require(String role) {
        Actor actor = verified();
        if (!actor.roles().contains(role)) throw forbidden();
        return actor;
    }

    public void lockActiveForWork(UUID user) {
        if (db.queryForList("SELECT id FROM identity.users WHERE id=? AND status='ACTIVE' FOR SHARE",
                UUID.class,user).isEmpty()) throw conflict();
    }

    public void grantProvider(UUID user) {
        if (!require("CUSTOMER").id().equals(user)) throw forbidden();
        db.update("INSERT INTO identity.user_roles(user_id,role) VALUES (?,'PROVIDER')",user);
        db.update("UPDATE identity.users SET version=version+1,updated_at=now() WHERE id=?",user);
    }

    public void limitUpload(UUID user) { throttle.hit("upload",user,10); }

    void rotate(HttpServletResponse response, Actor actor, boolean mfa) {
        revoke();
        issue(response,actor,token(),mfa);
    }

    void logout(HttpServletResponse response) {
        signedIn();
        revoke();
        cookie(response,"",0);
    }

    private void revoke() {
        if (current()==null || db.update("""
                UPDATE identity.sessions SET revoked_at=now(),updated_at=now(),version=version+1
                WHERE id=? AND revoked_at IS NULL
                """,current().id()) != 1) throw unauthorized();
    }

    private void issue(HttpServletResponse response, Actor actor, String csrf, boolean mfa) {
        String raw = token();
        long seconds = actor == null ? 600 : actor.admin() ? 28800 : 604800;
        Instant now = clock.instant();
        db.update("""
                INSERT INTO identity.sessions(user_id,token_hash,csrf_token_hash,expires_at,last_seen_at,mfa_verified_at)
                VALUES(?,?,?,?,?,?)
                """, actor == null ? null : actor.id(),hash(raw),hash(csrf),Timestamp.from(now.plusSeconds(seconds)),
                Timestamp.from(now),mfa ? Timestamp.from(now) : null);
        cookie(response,raw,seconds);
    }

    private void cookie(HttpServletResponse response, String value, long seconds) {
        response.addHeader("Set-Cookie",ResponseCookie.from(COOKIE,value).httpOnly(true).secure(secure)
                .sameSite("Lax").path("/").maxAge(seconds).build().toString());
    }
}
