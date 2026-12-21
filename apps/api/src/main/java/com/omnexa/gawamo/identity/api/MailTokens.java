package com.omnexa.gawamo.identity.api;

import java.util.Optional;
import java.util.UUID;

public interface MailTokens {
    record Letter(String recipient, String path, String token) {
        @Override public String toString() { return "Letter[redacted]"; }
    }
    Optional<Letter> read(UUID id);
    void discard(UUID id);
    void expire();
}
