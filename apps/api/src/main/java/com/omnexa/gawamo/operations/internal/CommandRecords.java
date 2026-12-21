package com.omnexa.gawamo.operations.internal;

import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.MDC;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import tools.jackson.databind.json.JsonMapper;
import com.omnexa.gawamo.operations.api.AuditEvents;
import com.omnexa.gawamo.shared.*;
import com.omnexa.gawamo.shared.web.Failure;
import com.omnexa.gawamo.shared.web.Page;
import static com.omnexa.gawamo.shared.security.Secrets.hash;

@Service
@Transactional(propagation = Propagation.MANDATORY)
class CommandRecords implements Audit, AuditEvents, Idempotency {
    private final JdbcTemplate db;
    private final JsonMapper mapper;

    CommandRecords(JdbcTemplate db, JsonMapper mapper) {
        this.db = db;
        this.mapper = mapper;
    }

    public void record(UUID actor, String action, String targetType, UUID target, String reason) {
        String request = MDC.get("requestId");
        db.update("""
                INSERT INTO operations.audit_log(actor_user_id,action,target_type,target_id,reason,request_id)
                VALUES(?,?,?,?,?,?)
                """, actor, action, targetType, target, reason, request == null ? UUID.randomUUID() : UUID.fromString(request));
    }

    public Page<Event> search(UUID auditor, String action, UUID targetId, Instant from, Instant to, String cursor, int limit) {
        String query = "SELECT id, occurred_at AS created_at, action, target_type FROM operations.audit_search WHERE true";
        var args = new ArrayList<Object>();
        if (action != null) {
            query += " AND action = ?";
            args.add(action);
        }
        if (targetId != null) {
            query += " AND target_id = ?";
            args.add(targetId);
        }
        if (from != null) {
            query += " AND occurred_at >= ?";
            args.add(Timestamp.from(from));
        }
        if (to != null) {
            query += " AND occurred_at < ?";
            args.add(Timestamp.from(to));
        }
        var page = Page.query(db, query, (row, index) -> new Event(row.getObject("id", UUID.class),
                row.getTimestamp("created_at").toInstant(), row.getString("action"), row.getString("target_type")),
                cursor, limit, args.toArray());
        record(auditor, "AUDIT_SEARCH", "AUDIT_LOG", auditor, null);
        return page;
    }

    public UUID once(UUID actor, String scope, UUID key, Object payload, int status, Supplier<UUID> mutation) {
        byte[] digest = hash(mapper.writeValueAsBytes(payload));
        byte[] keyHash = hash(key.toString());
        int inserted = db.update("""
                INSERT INTO operations.idempotency_keys(actor_user_id,route_scope,key_hash,request_hash,expires_at)
                VALUES(?,?,?,?,now()+interval '24 hours') ON CONFLICT(actor_user_id,route_scope,key_hash) DO UPDATE
                SET request_hash=excluded.request_hash,expires_at=excluded.expires_at,response_reference=null,response_code=null
                WHERE operations.idempotency_keys.expires_at<=now()
                """, actor, scope, keyHash, digest);
        if (inserted == 0) {
            return db.queryForObject("""
                    SELECT request_hash,response_reference FROM operations.idempotency_keys
                    WHERE actor_user_id=? AND route_scope=? AND key_hash=?
                    """, (row,n) -> {
                if (!MessageDigest.isEqual(row.getBytes(1), digest) || row.getObject(2) == null)
                    throw new Failure(409,"IDEMPOTENCY_CONFLICT");
                return row.getObject(2, UUID.class);
            }, actor, scope, keyHash);
        }
        UUID result = mutation.get();
        db.update("""
                UPDATE operations.idempotency_keys SET response_reference=?,response_code=?
                WHERE actor_user_id=? AND route_scope=? AND key_hash=?
                """, result, status, actor, scope, keyHash);
        return result;
    }
}
