package com.omnexa.gawamo.shared;

import java.util.UUID;
import java.util.function.Supplier;

public interface Idempotency {
    UUID once(UUID actor, String scope, UUID key, Object payload, int status, Supplier<UUID> mutation);
}
