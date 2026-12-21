package com.omnexa.gawamo.trust.api;

import java.util.UUID;
import java.util.function.Supplier;

public interface CashDisputeTransaction {
    UUID open(UUID actor, UUID booking, long expectedVersion, Supplier<UUID> createCaseAndHold);
}