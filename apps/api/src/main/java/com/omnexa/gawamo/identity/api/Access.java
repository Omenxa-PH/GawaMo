package com.omnexa.gawamo.identity.api;

import java.util.UUID;

public interface Access {
    Actor signedIn();
    Actor verified();
    Actor require(String role);
    void lockActiveForWork(UUID user);
    void grantProvider(UUID user);
    void limitUpload(UUID user);
}
