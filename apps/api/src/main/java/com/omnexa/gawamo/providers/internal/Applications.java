package com.omnexa.gawamo.providers.internal;

import java.time.*;
import java.util.*;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.jdbc.core.*;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import com.omnexa.gawamo.shared.*;
import com.omnexa.gawamo.shared.web.*;
import static com.omnexa.gawamo.shared.web.Failure.*;

@Service
class Applications {
    record Evidence(UUID assetId,String documentType,LocalDate expiresOn) {}
    record Document(UUID id,UUID assetId,String documentType,LocalDate expiresOn,String reviewStatus) {}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Summary(UUID id,UUID providerId,String status,Instant submittedAt,long version) {}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Application(UUID id,UUID providerId,String status,Instant submittedAt,long version,
                       List<Document> documents,String reason) {}
    record DocumentDecision(UUID documentId,String decision) {}
    record Decision(Long expectedVersion,String reason,List<DocumentDecision> documentDecisions) {}

    private static final RowMapper<Summary> SUMMARY=(r,n) -> new Summary(r.getObject("id",UUID.class),
            r.getObject("provider_id",UUID.class),r.getString("status"),
            r.getTimestamp("submitted_at")==null?null:r.getTimestamp("submitted_at").toInstant(),r.getLong("version"));
    private final JdbcTemplate db;
    private final Profiles profiles;
    private final PrivateAssets assets;
    private final Publication events;
    private final Audit audit;
    private final Clock clock;
    private final boolean local;

    Applications(JdbcTemplate db,Profiles profiles,PrivateAssets assets,Publication events,Audit audit,Clock clock,Environment env) {
        this.db=db;
        this.profiles=profiles;
        this.assets=assets;
        this.events=events;
        this.audit=audit;
        this.clock=clock;
        local=Set.of("local","test").contains(env.getRequiredProperty("app.env"));
    }

    private List<Document> documents(UUID id) {
        return db.query("""
                SELECT id,asset_id,document_type,expires_on,review_status FROM providers.verification_documents
                WHERE application_id=? ORDER BY id
                """,(r,n) -> new Document(r.getObject(1,UUID.class),r.getObject(2,UUID.class),r.getString(3),
                r.getObject(4,LocalDate.class),r.getString(5)),id);
    }

    Application detail(Summary row) {
        String reason=db.queryForObject("SELECT reason FROM providers.applications WHERE id=?",String.class,row.id());
        return new Application(row.id(),row.providerId(),row.status(),row.submittedAt(),row.version(),documents(row.id()),reason);
    }

    Summary find(UUID id,UUID provider,boolean lock) {
        return db.query("""
                SELECT * FROM providers.applications WHERE id=? AND
                    ((?::uuid IS NULL AND status<>'DRAFT') OR provider_id=?)
                """+(lock?" FOR UPDATE":""),SUMMARY,id,provider,provider).stream().findFirst().orElseThrow(Failure::missing);
    }

    Page<Application> own(UUID profile,String cursor,int limit) {
        return Page.query(db,"SELECT * FROM providers.applications WHERE provider_id=?",SUMMARY,cursor,limit,profile)
                .map(this::detail);
    }

    Page<Summary> queue(String status,String cursor,int limit) {
        check(status==null || Set.of("SUBMITTED","APPROVED","REJECTED").contains(status));
        return Page.query(db,"""
                SELECT * FROM providers.applications WHERE status<>'DRAFT' AND (?::text IS NULL OR status=?)
                """,SUMMARY,cursor,limit,status,status);
    }

    Application draft(UUID user,UUID id,Long expected,List<Evidence> evidence) {
        if (!local) throw unavailable();
        var p=profiles.own(user,true);
        if (id==null) {
            if (!Set.of("DRAFT","REJECTED").contains(p.status())) throw conflict();
            id=db.queryForObject("INSERT INTO providers.applications(provider_id) VALUES(?) RETURNING id",UUID.class,p.id());
            if (p.status().equals("REJECTED")) profiles.state(p.id(),"DRAFT");
        } else {
            Summary row=find(id,p.id(),true);
            version(expected,row.version());
            if (!row.status().equals("DRAFT") || !p.status().equals("DRAFT")) throw conflict();
            db.update("DELETE FROM providers.verification_documents WHERE application_id=?",id);
            db.update("UPDATE providers.applications SET version=version+1,updated_at=now() WHERE id=?",id);
        }
        check(evidence!=null && evidence.size()<=1);
        for (var doc:evidence) {
            check(doc!=null && "SYNTHETIC_ID".equals(doc.documentType()) && doc.expiresOn()!=null);
            assets.requireClean(user,doc.assetId(),"VERIFICATION");
            db.update("""
                    INSERT INTO providers.verification_documents(application_id,document_type,asset_id,expires_on)
                    VALUES(?,?,?,?)
                    """,id,doc.documentType(),doc.assetId(),doc.expiresOn());
        }
        return detail(find(id,p.id(),false));
    }

    private Document required(UUID user,UUID id,boolean enforceExpiry) {
        if (!local) throw unavailable();
        var docs=documents(id);
        if (docs.size()!=1) throw conflict();
        var doc=docs.getFirst();
        if (enforceExpiry && doc.expiresOn().isBefore(LocalDate.now(clock.withZone(ZoneId.of("Asia/Manila"))))) throw conflict();
        assets.requireClean(user,doc.assetId(),"VERIFICATION");
        return doc;
    }

    UUID submit(UUID user,UUID id,Long expected) {
        var p=profiles.own(user,true);
        var row=find(id,p.id(),true);
        version(expected,row.version());
        if (!"DRAFT".equals(p.status()) || !"DRAFT".equals(row.status())) throw conflict();
        required(user,id,true);
        db.update("""
                UPDATE providers.applications SET status='SUBMITTED',submitted_at=now(),updated_at=now(),version=version+1 WHERE id=?
                """,id);
        profiles.state(p.id(),"PENDING");
        audit.record(user,"APPLICATION_SUBMITTED","APPLICATION",id,null);
        events.append("ProviderApplicationSubmitted",id);
        return id;
    }

    UUID decide(UUID verifier,UUID id,Decision body,boolean approve) {
        var p=profiles.find(find(id,null,false).providerId(),true);
        if (p.user().equals(verifier)) throw forbidden();
        Summary row=find(id,null,true);
        version(body.expectedVersion(),row.version());
        if (!"SUBMITTED".equals(row.status()) || !"PENDING".equals(p.status())) throw conflict();
        Document doc=required(p.user(),id,approve);
        String reason=text(body.reason(),500);
        var choices=body.documentDecisions();
        check(choices!=null && choices.size()==1 && choices.getFirst()!=null);
        var choice=choices.getFirst();
        check(doc.id().equals(choice.documentId()) && ("ACCEPTED".equals(choice.decision()) || "REJECTED".equals(choice.decision())));
        if (approve && !"ACCEPTED".equals(choice.decision())) throw conflict();
        String status=approve?"APPROVED":"REJECTED";
        db.update("UPDATE providers.verification_documents SET review_status=? WHERE id=?",choice.decision(),doc.id());
        db.update("""
                UPDATE providers.applications SET status=?,reviewer_user_id=?,reason=?,decided_at=now(),
                    version=version+1,updated_at=now() WHERE id=?
                """,status,verifier,reason,id);
        profiles.state(p.id(),status);
        audit.record(verifier,"APPLICATION_"+status,"APPLICATION",id,reason);
        events.append("ProviderDecisionRecorded",id);
        return id;
    }

    UUID changeStatus(UUID actor,UUID id,Long expected,String reason,boolean suspend) {
        var p=profiles.find(id,true);
        if (p.user().equals(actor)) throw forbidden();
        version(expected,p.version());
        if (suspend ? !"APPROVED".equals(p.status()) : !"SUSPENDED".equals(p.status()) || !profiles.validApproval(id))
            throw conflict();
        if (!suspend) {
            UUID application=db.queryForObject("""
                    SELECT id FROM providers.applications WHERE provider_id=? AND status='APPROVED'
                    """,UUID.class,id);
            required(p.user(),application,true);
        }
        profiles.state(id,suspend?"SUSPENDED":"APPROVED");
        audit.record(actor,suspend?"PROVIDER_SUSPENDED":"PROVIDER_REINSTATED","PROVIDER",id,text(reason,500));
        return id;
    }
}
