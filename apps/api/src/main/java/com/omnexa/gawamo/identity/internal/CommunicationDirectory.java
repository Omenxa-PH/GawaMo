package com.omnexa.gawamo.identity.internal;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import com.omnexa.gawamo.identity.api.CommunicationAccounts;

@Service
class CommunicationDirectory implements CommunicationAccounts {
    private final JdbcTemplate db;

    CommunicationDirectory(JdbcTemplate db) { this.db=db; }

    @Override public String displayName(UUID user) {
        return db.queryForObject("SELECT display_name FROM identity.users WHERE id=?",String.class,user);
    }

    @Override public Optional<String> activeMail(UUID user) {
        return db.queryForList("SELECT email_normalized FROM identity.users WHERE id=? AND status='ACTIVE'",
                String.class,user).stream().findFirst();
    }

    @Override public boolean activeSupport(UUID user) {
        return Boolean.TRUE.equals(db.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM identity.users JOIN identity.user_roles ON user_id=users.id
                    WHERE users.id=? AND users.status='ACTIVE' AND role='ADMIN_SUPPORT')
                """,Boolean.class,user));
    }
}