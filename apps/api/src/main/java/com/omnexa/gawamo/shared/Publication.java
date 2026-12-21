package com.omnexa.gawamo.shared;

import java.util.UUID;

public interface Publication {
    void append(String eventType, UUID aggregateId);
}
