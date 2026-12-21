package com.omnexa.gawamo.messaging.internal;

import java.time.Instant;
import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import com.omnexa.gawamo.shared.web.Failure;
import com.omnexa.gawamo.shared.web.Page;

@Service
class Notifications {
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record View(UUID id, String type, String resourceType, UUID resourceId, Instant createdAt, Instant readAt) {}

    private final JdbcTemplate db;

    Notifications(JdbcTemplate db) { this.db=db; }

    Page<View> list(UUID actor, boolean unread, String cursor, int limit) {
        return Page.query(db,"SELECT * FROM messaging.notifications WHERE user_id=?"+(unread?" AND read_at IS NULL":""),
                (row,index) -> new View(row.getObject("id",UUID.class),row.getString("type"),row.getString("resource_type"),
                        row.getObject("resource_id",UUID.class),row.getTimestamp("created_at").toInstant(),
                        row.getTimestamp("read_at")==null?null:row.getTimestamp("read_at").toInstant()),cursor,limit,actor);
    }

    void read(UUID actor, UUID id) {
        if (db.update("UPDATE messaging.notifications SET read_at=coalesce(read_at,clock_timestamp()) WHERE user_id=? AND id=?",actor,id)==0)
            throw Failure.missing();
    }
}