package com.omnexa.gawamo.providers.internal;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import com.omnexa.gawamo.providers.api.ApplicationNotices;

@Service
class ApplicationNoticeLookup implements ApplicationNotices {
    private final JdbcTemplate db;

    ApplicationNoticeLookup(JdbcTemplate db) { this.db=db; }

    @Override public Optional<UUID> applicant(UUID application) {
        return db.queryForList("""
                SELECT profiles.user_id FROM providers.applications applications
                JOIN providers.profiles profiles ON profiles.id=applications.provider_id WHERE applications.id=?
                """,UUID.class,application).stream().findFirst();
    }
}