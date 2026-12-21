package com.omnexa.gawamo.identity.internal;

import java.util.*;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import com.omnexa.gawamo.identity.api.Actor;
import com.omnexa.gawamo.shared.Audit;
import com.omnexa.gawamo.shared.security.Secrets;
import static com.omnexa.gawamo.shared.web.Failure.*;

@RestController
@RequestMapping("/api/v1/auth")
class Authentication {
    record Registration(String email, String password, String displayName, String termsVersion, String privacyNoticeVersion) {}
    record Login(String email, String password) {}
    record Email(String email) {}
    record Verify(String token) {}
    record Reset(String token, String newPassword) {}
    record Credential(UUID id, String passwordHash, String status) {}

    private static final Map<String,String> ACCEPTED = Map.of("message","If eligible, you will receive an email.");
    private final JdbcTemplate db;
    private final Sessions sessions;
    private final PasswordEncoder passwords;
    private final String dummyHash;
    private final Tokens tokens;
    private final Throttle throttle;
    private final Audit audit;
    private final boolean local;

    Authentication(JdbcTemplate db, Sessions sessions, PasswordEncoder passwords, Tokens tokens,
                   Throttle throttle, Audit audit, Environment env) {
        this.db = db;
        this.sessions = sessions;
        this.passwords = passwords;
        this.dummyHash = passwords.encode(Secrets.token());
        this.tokens = tokens;
        this.throttle = throttle;
        this.audit = audit;
        this.local = Set.of("local","test").contains(env.getRequiredProperty("app.env"));
    }

    private String email(String raw, String action) {
        String normalized = text(raw,254).toLowerCase(Locale.ROOT);
        check(normalized.matches("[a-z0-9._%+'-]+@[a-z0-9.-]+\\.[a-z]{2,63}"));
        throttle.hit(action,normalized,action.equals("login")?8:4);
        return normalized;
    }

    private String encode(String value) {
        check(value != null && value.codePointCount(0,value.length()) >= 12 && value.length() <= 256 && !value.isBlank());
        return passwords.encode(value);
    }

    @GetMapping("/csrf")
    Map<String,String> csrf(HttpServletResponse response) {
        return Map.of("csrfToken",sessions.bootstrap(response));
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Transactional
    public Map<String,String> register(@RequestBody Registration input) {
        if (!local) throw unavailable();
        String email = email(input.email(),"register");
        check("local-v1".equals(input.termsVersion()) && "local-v1".equals(input.privacyNoticeVersion()));
        String name = text(input.displayName(),80);
        UUID user = UUID.randomUUID();
        if (db.update("""
                INSERT INTO identity.users(id,email_normalized,password_hash,display_name,status,terms_version,privacy_notice_version)
                VALUES(?,?,?,?,'UNVERIFIED',?,?) ON CONFLICT (email_normalized) DO NOTHING
                """,user,email,encode(input.password()),name,input.termsVersion(),input.privacyNoticeVersion()) == 1) {
            db.update("INSERT INTO identity.user_roles(user_id,role) VALUES (?,'CUSTOMER')",user);
            tokens.issue(user,"VERIFY_EMAIL");
        }
        return ACCEPTED;
    }

    @PostMapping("/verify-email")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void verify(@RequestBody Verify input) {
        UUID user = tokens.consume(input.token(),"VERIFY_EMAIL");
        if (db.update("""
                UPDATE identity.users SET email_verified_at=now(),status='ACTIVE',updated_at=now(),version=version+1
                WHERE id=? AND status='UNVERIFIED'
                """,user)!=1) throw invalid();
        audit.record(user,"VERIFY_EMAIL","USER",user,null);
    }

    @PostMapping("/resend-verification")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Transactional
    public Map<String,String> resend(@RequestBody Email input) {
        return mail(input,"VERIFY_EMAIL","UNVERIFIED");
    }

    @PostMapping("/forgot-password")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Transactional
    public Map<String,String> forgot(@RequestBody Email input) {
        return mail(input,"RESET_PASSWORD","ACTIVE");
    }

    private Map<String,String> mail(Email input,String purpose,String status) {
        if (!local) throw unavailable();
        db.queryForList("SELECT id FROM identity.users WHERE email_normalized=? AND status=? FOR UPDATE",
                UUID.class,email(input.email(),purpose),status).forEach(user -> tokens.issue(user,purpose));
        return ACCEPTED;
    }

    @PostMapping("/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void reset(@RequestBody Reset input) {
        UUID user = tokens.consume(input.token(),"RESET_PASSWORD");
        db.update("UPDATE identity.users SET password_hash=?,updated_at=now(),version=version+1 WHERE id=?",
                encode(input.newPassword()),user);
        db.update("""
                UPDATE identity.sessions SET revoked_at=now(),updated_at=now(),version=version+1
                WHERE user_id=? AND revoked_at IS NULL
                """,user);
        audit.record(user,"RESET_PASSWORD","USER",user,null);
    }

    @PostMapping("/login")
    @Transactional
    public Actor login(@RequestBody Login input, HttpServletResponse response) {
        String email = email(input.email(),"login");
        check(input.password()!=null && !input.password().isEmpty() && input.password().length()<=256);
        var match = db.query("SELECT id,password_hash,status FROM identity.users WHERE email_normalized=? FOR UPDATE",
                (r,n) -> new Credential(r.getObject(1,UUID.class),r.getString(2),r.getString(3)),email)
                .stream().findFirst().orElse(new Credential(null,dummyHash,"DISABLED"));
        if (!passwords.matches(input.password(),match.passwordHash()) || match.status().equals("DISABLED"))
            throw unauthorized();
        Actor actor = sessions.actor(match.id());
        sessions.rotate(response,actor,false);
        return actor;
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void logout(HttpServletResponse response) { sessions.logout(response); }
}
