package com.omnexa.gawamo.providers.api;

import java.util.Optional;
import java.util.UUID;

public interface ApplicationNotices {
    Optional<UUID> applicant(UUID application);
}