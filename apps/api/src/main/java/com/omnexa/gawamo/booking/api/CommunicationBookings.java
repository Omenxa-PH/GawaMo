package com.omnexa.gawamo.booking.api;

import java.util.Optional;
import java.util.UUID;

public interface CommunicationBookings {
    record Parties(UUID customer, UUID provider, UUID providerAccount, boolean writable, UUID previousRequest) {
        public boolean includes(UUID actor) { return actor.equals(customer) || actor.equals(providerAccount); }
    }
    record QuoteNotice(UUID request, UUID customer, UUID providerAccount) {}

    Optional<Parties> booking(UUID booking, boolean lock);
    Optional<Parties> request(UUID request, UUID provider, boolean lock);
    Optional<QuoteNotice> quote(UUID quote);
    Optional<UUID> requestOwner(UUID request);
}