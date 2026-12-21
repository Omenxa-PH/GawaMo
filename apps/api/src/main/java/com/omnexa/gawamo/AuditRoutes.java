package com.omnexa.gawamo;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import jakarta.servlet.http.HttpServletRequest;
import com.omnexa.gawamo.identity.api.Access;
import com.omnexa.gawamo.operations.api.AuditEvents;
import com.omnexa.gawamo.shared.web.Page;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import static com.omnexa.gawamo.shared.web.Failure.check;

@RestController
class AuditRoutes {
    private static final Set<String> FILTERS = Set.of("action", "targetId", "from", "to", "cursor", "limit");
    private final Access access;
    private final AuditEvents events;

    AuditRoutes(Access access, AuditEvents events) {
        this.access = access;
        this.events = events;
    }

    @GetMapping("/api/v1/admin/audit")
    @Transactional
    public Page<AuditEvents.Event> search(@RequestParam(required=false) String action,
                                          @RequestParam(required=false) UUID targetId,
                                          @RequestParam(required=false) Instant from,
                                          @RequestParam(required=false) Instant to,
                                          @RequestParam(required=false) String cursor,
                                          @RequestParam(defaultValue="20") int limit,
                                          HttpServletRequest request) {
        UUID auditor = access.require("ADMIN_AUDITOR").id();
        check(request.getParameterMap().entrySet().stream().allMatch(entry -> FILTERS.contains(entry.getKey())
                && entry.getValue().length == 1 && !entry.getValue()[0].isBlank()));
        check(action == null || (action.length() <= 100 && !action.contains("\0")));
        check(from == null || to == null || from.isBefore(to));
        return events.search(auditor, action, targetId, from, to, cursor, limit);
    }
}