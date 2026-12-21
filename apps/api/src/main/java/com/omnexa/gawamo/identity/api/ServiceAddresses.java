package com.omnexa.gawamo.identity.api;

import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonInclude;

public interface ServiceAddresses {
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Address(UUID id, UUID areaId, String label, String line1, String line2, String postalCode, long version) {
        @Override public String toString() { return "Address[private]"; }
    }
    Address snapshot(UUID customer, UUID addressId);
}
