package com.omnexa.gawamo.providers.api;

import java.util.List;
import java.util.UUID;

public interface ProviderCatalog {
    record Owner(UUID id, String publicName, List<UUID> areaIds, boolean eligible) {}

    // Public read interfaces owned by providers and defined in Flyway.
    String PUBLIC_PROFILES = "providers.catalog_profiles";
    String ACTIVE_SERVICE_AREAS = "providers.catalog_service_areas";

    Owner owner(UUID user, boolean lock);
    UUID account(UUID provider, boolean lock);
}
