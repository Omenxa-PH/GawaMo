package com.omnexa.gawamo.identity.internal;

import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import com.omnexa.gawamo.identity.api.MailTokens;
import com.omnexa.gawamo.shared.Publication;
import com.omnexa.gawamo.shared.security.Secrets.Vault;
import static com.omnexa.gawamo.shared.security.Secrets.*;
import static com.omnexa.gawamo.shared.web.Failure.*;
import static java.nio.charset.StandardCharsets.UTF_8;

@Service
class Tokens implements MailTokens {
    private final JdbcTemplate db;
    private final Clock clock;
    private final Vault vault;
    private final Publication events;

    Tokens(JdbcTemplate db, Clock clock, @Qualifier("mailVault") Vault vault, Publication events) {
        this.db = db;
        this.clock = clock;
        this.vault = vault;
        this.events = events;
    }

    // The caller owns the user lock. Reissuing immediately invalidates the previous link.
    void issue(UUID user, String purpose) {
        db.update("""
                UPDATE identity.one_time_tokens SET consumed_at=now()
                WHERE user_id=? AND purpose=? AND consumed_at IS NULL
                """,user,purpose);
        UUID id = UUID.randomUUID();
        String raw = token();
        db.update("""
                INSERT INTO identity.one_time_tokens(id,user_id,purpose,token_hash,expires_at) VALUES(?,?,?,?,?)
                """,id,user,purpose,hash(raw),Timestamp.from(clock.instant().plusSeconds(purpose.equals("VERIFY_EMAIL")?86400:1800)));
        db.update("INSERT INTO identity.mail_delivery(id,ciphertext) VALUES(?,?)",id,vault.seal(id,raw.getBytes(UTF_8)));
        events.append(purpose,id);
    }

    UUID consume(String raw, String purpose) {
        check(raw != null && raw.matches("[A-Za-z0-9_-]{43}"));
        byte[] digest = hash(raw);
        var users = db.query("""
                SELECT u.id,t.token_hash FROM identity.one_time_tokens t JOIN identity.users u ON u.id=t.user_id
                WHERE t.token_hash=? AND t.purpose=? AND u.status<>'DISABLED' FOR UPDATE OF u
                """,(r,n) -> {
            if (!MessageDigest.isEqual(digest,r.getBytes(2))) throw invalid();
            return r.getObject(1,UUID.class);
        },digest,purpose);
        if (users.isEmpty() || db.update("""
                UPDATE identity.one_time_tokens SET consumed_at=now()
                WHERE token_hash=? AND consumed_at IS NULL AND expires_at>?
                """,digest,Timestamp.from(clock.instant())) != 1) throw invalid();
        db.update("""
                DELETE FROM identity.mail_delivery WHERE id IN
                (SELECT id FROM identity.one_time_tokens WHERE token_hash=?)
                """,digest);
        return users.getFirst();
    }

    public Optional<Letter> read(UUID id) {
        return db.query("""
                SELECT u.email_normalized,t.purpose,d.ciphertext FROM identity.one_time_tokens t
                JOIN identity.mail_delivery d ON d.id=t.id JOIN identity.users u ON u.id=t.user_id
                WHERE t.id=? AND t.consumed_at IS NULL AND t.expires_at>? AND u.status<>'DISABLED'
                """,(r,n) -> new Letter(r.getString(1),r.getString(2).equals("VERIFY_EMAIL")?"/verify-email":"/reset-password",
                new String(vault.open(id,r.getBytes(3)),UTF_8)),id,Timestamp.from(clock.instant())).stream().findFirst();
    }

    public void discard(UUID id) { db.update("DELETE FROM identity.mail_delivery WHERE id=?",id); }
    public void expire() {
        db.update("""
                DELETE FROM identity.mail_delivery d USING identity.one_time_tokens t
                WHERE d.id=t.id AND (t.consumed_at IS NOT NULL OR t.expires_at<=?)
                """,Timestamp.from(clock.instant()));
        db.update("DELETE FROM identity.rate_limits WHERE expires_at<now()-interval '1 minute'");
    }
}
