package com.omnexa.gawamo.payments.api;

import java.util.UUID;
import java.util.function.Supplier;

public interface CashDisputes {
    UUID dispute(UUID actor, UUID booking, long expectedVersion, Supplier<UUID> openCaseAndHold);
}