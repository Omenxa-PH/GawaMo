package com.omnexa.gawamo.booking.api;

import java.util.Optional;
import java.util.UUID;

public interface CashBookings {
    enum Status { PENDING, CONFIRMED, DECLINED, EXPIRED, CANCELLED, IN_PROGRESS, COMPLETION_REQUESTED, COMPLETED }

    record Snapshot(UUID customer, UUID provider, Status status, boolean held, long priceCentavos,
                    String currency, boolean previouslyConfirmed) {
        public boolean participant(UUID actor) {
            return actor.equals(customer) || actor.equals(provider);
        }

        public boolean cashEligible() {
            return switch (status) {
                case CONFIRMED, IN_PROGRESS, COMPLETION_REQUESTED, COMPLETED -> true;
                case CANCELLED -> previouslyConfirmed;
                default -> false;
            };
        }
    }

    Optional<Snapshot> snapshot(UUID booking, boolean lock);
}