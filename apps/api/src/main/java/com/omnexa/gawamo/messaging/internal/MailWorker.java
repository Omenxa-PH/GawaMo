package com.omnexa.gawamo.messaging.internal;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.*;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import com.omnexa.gawamo.identity.api.MailTokens;

@Component
@EnableScheduling
public class MailWorker {
    private final MailTokens tokens;
    private final JdbcTemplate db;
    private final TransactionTemplate tx;
    private final String origin;
    private final Path mailbox;

    public MailWorker(MailTokens tokens,JdbcTemplate db,TransactionTemplate tx,Environment env) {
        this.tokens=tokens;
        this.db=db;
        this.tx=tx;
        origin=env.getRequiredProperty("app.public-base-url");
        String path=env.getProperty("APP_LOCAL_MAIL_DIR","");
        mailbox="local".equals(env.getProperty("app.env")) && !path.isBlank() ? Path.of(path) : null;
    }

    @Scheduled(fixedDelay=60000,initialDelay=30000)
    void cleanup() { tokens.expire(); }

    @Scheduled(fixedDelay=2000,initialDelay=2000)
    public void deliver() {
        if (mailbox==null) return;
        var claimed = db.queryForList("""
                WITH picked AS (
                    SELECT id FROM messaging.outbox
                    WHERE event_type IN ('VERIFY_EMAIL','RESET_PASSWORD')
                    AND ((status='PENDING' AND next_attempt_at<=now()) OR (status='PROCESSING' AND lease_until<now()))
                    ORDER BY next_attempt_at,id LIMIT 8 FOR UPDATE SKIP LOCKED
                )
                UPDATE messaging.outbox o SET status='PROCESSING',attempts=attempts+1,lease_until=now()+interval '1 minute',
                    version=version+1,updated_at=now() FROM picked WHERE o.id=picked.id RETURNING aggregate_id
                """,UUID.class);
        for (UUID id:claimed) {
            try {
                var letter=tokens.read(id);
                if (letter.isPresent()) send(id,letter.get());
                tx.executeWithoutResult(s -> {
                    tokens.discard(id);
                    db.update("""
                            UPDATE messaging.outbox SET status='SENT',lease_until=null,last_error_code=null,
                            updated_at=now(),version=version+1 WHERE aggregate_id=? AND status='PROCESSING'
                            """,id);
                });
            } catch (RuntimeException | IOException failure) {
                db.update("""
                        UPDATE messaging.outbox SET status=CASE WHEN attempts>=6 THEN 'DEAD' ELSE 'PENDING' END,
                        next_attempt_at=now()+power(2,least(attempts,6))*interval '1 second',lease_until=null,
                        last_error_code='DELIVERY_FAILED',updated_at=now(),version=version+1
                        WHERE aggregate_id=? AND status='PROCESSING'
                        """,id);
            }
        }
    }

    // Loopback development only. A private file acts as the recipient's mailbox.
    private void send(UUID id, MailTokens.Letter letter) throws IOException {
        Files.createDirectories(mailbox,PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
        if (Files.isSymbolicLink(mailbox) || !Files.getPosixFilePermissions(mailbox)
                .equals(PosixFilePermissions.fromString("rwx------"))) throw new IOException("Unsafe mailbox permissions");
        Path output=mailbox.resolve(id+".eml");
        if (Files.exists(output)) return;
        Path tmp=Files.createTempFile(mailbox,"delivery-",".tmp",
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        try {
            Files.writeString(tmp,"To: "+letter.recipient()+"\nSubject: GawaMo local account link\n\n"
                    +origin+letter.path()+"#token="+letter.token()+"\n");
            Files.move(tmp,output,StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
