package com.omnexa.gawamo.operations.api;

import java.time.Instant;
import java.util.UUID;
import com.omnexa.gawamo.shared.web.Page;

public interface AuditEvents {
    record Event(UUID id, Instant occurredAt, String action, String targetType) {}

    Page<Event> search(UUID auditor, String action, UUID targetId, Instant from, Instant to, String cursor, int limit);
}