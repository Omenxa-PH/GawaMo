package com.omnexa.gawamo.booking.api;

import java.util.UUID;

public interface TrustBookings {
    record Snapshot(UUID customer, UUID providerAccount, UUID providerId, String status, boolean held, long version) {
        public boolean participant(UUID actor) { return actor.equals(customer) || actor.equals(providerAccount); }

        public boolean disputable() {
            return switch (status) {
                case "CONFIRMED", "IN_PROGRESS", "COMPLETION_REQUESTED", "COMPLETED" -> true;
                default -> false;
            };
        }
    }

    Snapshot caseBooking(UUID booking, boolean lock);
    void hold(UUID booking, UUID actor, Snapshot current, boolean held);
}