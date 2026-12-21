package com.omnexa.gawamo.payments.api;

import java.util.UUID;

public interface CashReconciliation {
    void reconcile(UUID booking);
}