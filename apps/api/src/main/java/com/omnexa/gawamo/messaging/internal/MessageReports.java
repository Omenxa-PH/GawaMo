package com.omnexa.gawamo.messaging.internal;

import java.time.Instant;
import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import com.omnexa.gawamo.identity.api.CommunicationAccounts;
import com.omnexa.gawamo.shared.Audit;
import com.omnexa.gawamo.shared.web.Failure;
import com.omnexa.gawamo.shared.web.Page;
import static com.omnexa.gawamo.shared.web.Failure.*;

@Service
class MessageReports {
    record NewReport(UUID messageId, String reason) {}
    record Assignment(UUID assigneeId) {}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Report(UUID id, UUID assigneeId) {}
    record Evidence(UUID id, UUID messageId, String body, String reason, Instant createdAt) {}

    private static final RowMapper<Report> REPORT=(row,index) -> new Report(row.getObject("id",UUID.class),row.getObject("assignee_user_id",UUID.class));
    private final JdbcTemplate db;
    private final Conversations conversations;
    private final CommunicationAccounts accounts;
    private final Audit audit;

    MessageReports(JdbcTemplate db, Conversations conversations, CommunicationAccounts accounts, Audit audit) {
        this.db=db; this.conversations=conversations; this.accounts=accounts; this.audit=audit;
    }

    UUID create(UUID actor, UUID thread, NewReport input) {
        conversations.own(actor,thread,false);
        check(input.messageId!=null);
        var target=conversations.message(thread,input.messageId);
        if (actor.equals(target.senderId())) throw missing();
        String reason=text(input.reason,500);
        var saved=db.queryForList("""
                INSERT INTO messaging.message_reports(conversation_id,reporter_user_id,message_id,reason) VALUES(?,?,?,?)
                ON CONFLICT(reporter_user_id,message_id) DO NOTHING RETURNING id
                """,UUID.class,thread,actor,input.messageId,reason);
        if (!saved.isEmpty()) return saved.getFirst();
        return db.queryForObject("SELECT id FROM messaging.message_reports WHERE reporter_user_id=? AND message_id=?",
                UUID.class,actor,input.messageId);
    }

    Report receipt(UUID actor, UUID thread, UUID report) {
        conversations.own(actor,thread,false);
        return db.queryForList("SELECT id FROM messaging.message_reports WHERE id=? AND conversation_id=? AND reporter_user_id=?",
                UUID.class,report,thread,actor).stream().findFirst().map(id -> new Report(id,null)).orElseThrow(Failure::missing);
    }

    Page<Report> list(String cursor, int limit) {
        return Page.query(db,"SELECT id,assignee_user_id,created_at FROM messaging.message_reports",REPORT,cursor,limit);
    }

    void assign(UUID operator, UUID id, Assignment input) {
        check(input.assigneeId!=null);
        Report report=db.query("SELECT id,assignee_user_id FROM messaging.message_reports WHERE id=? FOR UPDATE",REPORT,id)
                .stream().findFirst().orElseThrow(Failure::missing);
        if (!accounts.activeSupport(input.assigneeId)) throw missing();
        if (input.assigneeId.equals(report.assigneeId)) return;
        if (report.assigneeId!=null) throw conflict();
        db.update("UPDATE messaging.message_reports SET assignee_user_id=? WHERE id=?",input.assigneeId,id);
        audit.record(operator,"MESSAGE_REPORT_ASSIGNED","MESSAGE_REPORT",id,null);
    }

    Evidence evidence(UUID agent, UUID id) {
        Evidence evidence=db.query("""
                SELECT report.id,report.message_id,message.body,report.reason,message.created_at
                FROM messaging.message_reports report JOIN messaging.messages message
                    ON message.conversation_id=report.conversation_id AND message.id=report.message_id
                WHERE report.id=? AND report.assignee_user_id=?
                """,(row,index) -> new Evidence(row.getObject("id",UUID.class),row.getObject("message_id",UUID.class),
                row.getString("body"),row.getString("reason"),row.getTimestamp("created_at").toInstant()),id,agent)
                .stream().findFirst().orElseThrow(Failure::missing);
        audit.record(agent,"MESSAGE_REPORT_EVIDENCE_READ","MESSAGE_REPORT",id,null);
        return evidence;
    }
}