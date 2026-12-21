package com.omnexa.gawamo.shared;

import java.util.UUID;

public interface Audit {
    void record(UUID actor, String action, String targetType, UUID target, String reason);
}
