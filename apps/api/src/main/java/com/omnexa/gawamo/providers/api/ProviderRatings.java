package com.omnexa.gawamo.providers.api;

import java.util.UUID;

public interface ProviderRatings {
    record Rating(int count,Double average) {}

    Rating visible(UUID provider);
}