package com.omnexa.gawamo.identity.api;

import java.util.List;
import java.util.UUID;

public record Actor(UUID id, String email, String displayName, String status, List<String> roles,
                    boolean emailVerified, long version) {
    public boolean admin() { return roles.stream().anyMatch(r -> r.startsWith("ADMIN_")); }
}
