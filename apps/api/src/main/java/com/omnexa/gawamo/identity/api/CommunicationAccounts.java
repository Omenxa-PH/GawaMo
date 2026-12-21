package com.omnexa.gawamo.identity.api;

import java.util.Optional;
import java.util.UUID;

public interface CommunicationAccounts {
    String displayName(UUID user);
    Optional<String> activeMail(UUID user);
    boolean activeSupport(UUID user);
}