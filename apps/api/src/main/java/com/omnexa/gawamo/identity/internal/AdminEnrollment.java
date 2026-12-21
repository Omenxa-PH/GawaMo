package com.omnexa.gawamo.identity.internal;

import java.io.Console;
import java.nio.file.*;
import java.sql.*;
import java.time.Clock;
import java.util.*;
import org.apache.commons.codec.binary.Base32;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import com.omnexa.gawamo.shared.security.Secrets;

/** Separate console process. The web database role cannot insert admin roles or factors. */
public final class AdminEnrollment {
    private AdminEnrollment() {}

    public static void main(String[] args) throws Exception {
        Console console=System.console();
        if (console==null || args.length!=1 || !Set.of("enroll","recover").contains(args[0]))
            throw new IllegalStateException("Use the supervised enrollment console");
        Properties env=new Properties();
        try (var reader=Files.newBufferedReader(Path.of(".env"))) { env.load(reader); }
        if (!"local".equals(env.getProperty("APP_ENV")) || !env.getProperty("APP_DB_URL").startsWith("jdbc:postgresql://127.0.0.1:"))
            throw new IllegalStateException("Local synthetic staff only");
        var vault=new Secrets.Vault(System.getenv("APP_MFA_KEY"));
        boolean recovery=args[0].equals("recover");
        String email=console.readLine("Verified synthetic staff email (.test): ").strip().toLowerCase(Locale.ROOT);
        if (!email.matches("[a-z0-9._+-]+@[a-z0-9.-]+\\.test")) throw new IllegalArgumentException("Invalid test email");
        UUID owner=UUID.fromString(console.readLine("Supervising owner's approval reference (UUID): "));
        UUID witness=recovery?UUID.fromString(console.readLine("Independent identity review reference (UUID): ")):null;
        if (owner.equals(witness)) throw new IllegalArgumentException("Separate verification required");
        String role=recovery?null:console.readLine("Scope (ADMIN_VERIFIER, ADMIN_OPS, ADMIN_AUDITOR, ADMIN_SUPPORT, ADMIN_PRIVACY): ");
        if (!recovery && !Set.of("ADMIN_VERIFIER","ADMIN_OPS","ADMIN_SUPPORT","ADMIN_AUDITOR","ADMIN_PRIVACY").contains(role))
            throw new IllegalArgumentException("Invalid staff scope");
        char[] password=console.readPassword("New password (12 to 256 characters): ");
        if (Character.codePointCount(password,0,password.length)<12 || password.length>256 || new String(password).isBlank()) throw new IllegalArgumentException("Invalid password");
        String encoded=new Argon2PasswordEncoder(16,32,1,19456,3).encode(new String(password));
        Arrays.fill(password,' ');
        byte[] secret=Secrets.random(20);
        console.printf("Enter this key in the supervised authenticator (SHA1, 6 digits, 30 seconds): %s%n",
                Base32.builder().get().encodeToString(secret));
        long step=AdminMfa.verifyCode(secret.clone(),new String(console.readPassword("Confirm a current code: ")),Clock.systemUTC());
        try (var db=DriverManager.getConnection(env.getProperty("APP_DB_URL"),env.getProperty("APP_MIGRATION_USER"),
                env.getProperty("APP_MIGRATION_PASSWORD"))) {
            db.setAutoCommit(false);
            UUID id=UUID.randomUUID();
            if (recovery) {
                try (var find=db.prepareStatement("""
                        SELECT u.id FROM identity.users u JOIN identity.admin_factors f ON f.user_id=u.id
                        WHERE u.email_normalized=? AND u.status='ACTIVE' FOR UPDATE OF u
                        """)) {
                    find.setString(1,email);
                    try (var result=find.executeQuery()) {
                        if (!result.next()) throw new IllegalStateException("No eligible staff account");
                        id=result.getObject(1,UUID.class);
                    }
                }
                run(db,"UPDATE identity.users SET password_hash=?,version=version+1,updated_at=now() WHERE id=?",encoded,id);
                run(db,"UPDATE identity.sessions SET revoked_at=now(),version=version+1,updated_at=now() WHERE user_id=? AND revoked_at IS NULL",id);
                run(db,"UPDATE identity.one_time_tokens SET consumed_at=now() WHERE user_id=? AND consumed_at IS NULL",id);
            } else {
                run(db,"""
                        INSERT INTO identity.users(id,email_normalized,password_hash,display_name,status,email_verified_at,terms_version,privacy_notice_version)
                        VALUES(?,?,?,'Pilot staff','ACTIVE',now(),'local-v1','local-v1')
                        """,id,email,encoded);
                run(db,"INSERT INTO identity.user_roles(user_id,role) VALUES(?,?)",id,role);
            }
            run(db,"""
                    INSERT INTO identity.admin_factors(user_id,ciphertext,last_step) VALUES(?,?,?)
                    ON CONFLICT(user_id) DO UPDATE SET ciphertext=excluded.ciphertext,last_step=excluded.last_step,
                    updated_at=now(),version=identity.admin_factors.version+1
                    """,id,vault.seal(id,secret),step);
            Arrays.fill(secret,(byte)0);
            run(db,"""
                    INSERT INTO operations.audit_log(action,target_type,target_id,request_id,reason)
                    VALUES(?,'USER',?,?,?)
                    """,recovery?"ADMIN_RECOVERED":"ADMIN_ENROLLED",id,owner,recovery?"Independent check "+witness:role);
            db.commit();
            console.printf("Recorded. Wait for the next code before signing in.%n");
        } catch (SQLException failure) {
            throw new IllegalStateException("Staff change failed. Check enrollment and local configuration.");
        }
    }

    private static void run(Connection db,String sql,Object... args) throws SQLException {
        try (var statement=db.prepareStatement(sql)) {
            for (int i=0;i<args.length;i++) statement.setObject(i+1,args[i]);
            statement.executeUpdate();
        }
    }
}
