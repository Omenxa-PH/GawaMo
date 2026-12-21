package com.omnexa.gawamo.identity.internal;

import java.time.Instant;
import java.util.*;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.omnexa.gawamo.shared.*;
import com.omnexa.gawamo.shared.web.*;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import static com.omnexa.gawamo.shared.web.Failure.*;

@RestController
@RequestMapping("/api/v1/admin/privacy-requests")
@Transactional
class PrivacyOperations {
    record Summary(UUID id,String kind,String status,Instant createdAt,long version) {}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Detail(Summary request,String description) {}
    record Claim(Long expectedVersion) {}
    record Resolution(Long expectedVersion,String outcome,String reason) {}
    private record Assignment(Summary request,UUID user) {}

    private static final String SCOPE="""
            FROM identity.privacy_requests WHERE user_id<>?
            AND user_id IN (SELECT id FROM identity.users WHERE email_normalized LIKE '%.test')
            """;
    private static final RowMapper<Summary> SUMMARY=(row,index) -> new Summary(row.getObject("id",UUID.class),
            row.getString("kind"),row.getString("status"),row.getTimestamp("created_at").toInstant(),row.getLong("version"));
    private final JdbcTemplate db;
    private final Sessions sessions;
    private final Audit audit;
    private final Idempotency keys;
    private final boolean synthetic;

    PrivacyOperations(JdbcTemplate db,Sessions sessions,Audit audit,Idempotency keys,Environment env) {
        this.db=db;
        this.sessions=sessions;
        this.audit=audit;
        this.keys=keys;
        synthetic=Set.of("local","test").contains(env.getRequiredProperty("app.env"));
    }

    private UUID operator() {
        if (!synthetic) throw missing();
        var actor=sessions.require("ADMIN_PRIVACY");
        if (!actor.email().endsWith(".test")) throw forbidden();
        return actor.id();
    }

    @GetMapping
    public Page<Summary> queue(@RequestParam(required=false) String cursor,@RequestParam(defaultValue="20") int limit) {
        UUID staff=operator();
        var page=Page.query(db,"SELECT id,kind,status,created_at,version "+SCOPE+
                " AND (status='OPEN' OR (status='IN_REVIEW' AND assignee_user_id=?))",SUMMARY,cursor,limit,staff,staff);
        audit.record(staff,"PRIVACY_QUEUE_READ","PRIVACY_QUEUE",staff,null);
        return page;
    }

    @GetMapping("/{id}")
    public Detail detail(@PathVariable UUID id) {
        UUID staff=operator();
        var detail=db.query("SELECT id,kind,status,created_at,version,description "+SCOPE+
                " AND id=? AND assignee_user_id=? AND status='IN_REVIEW' FOR SHARE",
                (row,index) -> new Detail(SUMMARY.mapRow(row,index),row.getString("description")),staff,id,staff)
                .stream().findFirst().orElseThrow(Failure::missing);
        audit.record(staff,"PRIVACY_READ","PRIVACY_REQUEST",id,null);
        return detail;
    }

    @PostMapping("/{id}/claim")
    public Summary claim(@PathVariable UUID id,@RequestHeader("Idempotency-Key") UUID key,@RequestBody Claim body) {
        UUID staff=operator();
        UUID ref=keys.once(staff,"privacy/"+id+"/claim",key,body,200,() -> {
            var request=db.query("SELECT id,kind,status,created_at,version "+SCOPE+" AND id=? AND status='OPEN' FOR UPDATE",
                    SUMMARY,staff,id).stream().findFirst().orElseThrow(Failure::missing);
            version(body.expectedVersion(),request.version());
            db.update("""
                    UPDATE identity.privacy_requests SET assignee_user_id=?,status='IN_REVIEW',updated_at=now(),version=version+1
                    WHERE id=?
                    """,staff,id);
            audit.record(staff,"PRIVACY_CLAIMED","PRIVACY_REQUEST",id,null);
            return id;
        });
        return result(staff,ref);
    }

    @PostMapping("/{id}/resolve")
    public Summary resolve(@PathVariable UUID id,@RequestHeader("Idempotency-Key") UUID key,@RequestBody Resolution body) {
        UUID staff=operator();
        UUID ref=keys.once(staff,"privacy/"+id+"/resolve",key,body,200,() -> {
            var assigned=db.query("SELECT id,kind,status,created_at,version,user_id "+SCOPE+
                    " AND id=? AND assignee_user_id=? AND status='IN_REVIEW' FOR UPDATE",
                    (row,index) -> new Assignment(SUMMARY.mapRow(row,index),row.getObject("user_id",UUID.class)),staff,id,staff)
                    .stream().findFirst().orElseThrow(Failure::missing);
            version(body.expectedVersion(),assigned.request().version());
            String reason=text(body.reason(),500);
            String allowed=switch (assigned.request().kind()) {
                case "ACCESS","CORRECTION" -> "HANDOFF";
                case "DELETION" -> "PRESERVED";
                case "DEACTIVATION" -> "DEACTIVATED";
                default -> throw conflict();
            };
            check(allowed.equals(body.outcome()) || "REFUSED".equals(body.outcome()));
            if ("DEACTIVATED".equals(body.outcome())) deactivate(assigned.user());
            db.update("""
                    UPDATE identity.privacy_requests SET status='RESOLVED',resolved_at=now(),outcome=?,resolution_reason=?,
                        version=version+1,updated_at=now() WHERE id=?
                    """,body.outcome(),reason,id);
            audit.record(staff,"PRIVACY_RESOLVED","PRIVACY_REQUEST",id,body.outcome());
            return id;
        });
        return result(staff,ref);
    }

    private void deactivate(UUID user) {
        if (db.queryForList("SELECT id FROM identity.users WHERE id=? AND status='ACTIVE' FOR UPDATE",
                UUID.class,user).isEmpty()) throw conflict();
        if (db.queryForObject("""
                SELECT EXISTS (SELECT FROM identity.user_roles WHERE user_id=? AND role NOT IN ('CUSTOMER','PROVIDER'))
                    OR EXISTS (SELECT FROM booking.deactivation_blocks WHERE user_id=?)
                """,Boolean.class,user,user)) throw conflict();
        db.update("UPDATE identity.users SET status='DISABLED',updated_at=now(),version=version+1 WHERE id=?",user);
    }

    private Summary result(UUID staff,UUID id) {
        return db.query("SELECT id,kind,status,created_at,version "+SCOPE+" AND id=? AND assignee_user_id=?",
                SUMMARY,staff,id,staff).stream().findFirst().orElseThrow(Failure::missing);
    }
}