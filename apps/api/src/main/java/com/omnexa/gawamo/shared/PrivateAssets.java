package com.omnexa.gawamo.shared;

import java.util.UUID;
import java.util.function.BooleanSupplier;

public interface PrivateAssets {
    record Asset(UUID id,String scanStatus,String mediaType,long byteSize) {}
    record Content(String mediaType,byte[] data) {}
    interface Reference {
        boolean references(UUID asset);
    }
    Asset upload(UUID owner,String purpose,String type,byte[] bytes);
    Asset status(UUID user,UUID id,boolean reviewer);
    Content read(UUID user,UUID id,boolean reviewer);
    void requireClean(UUID owner,UUID id,String purpose);
    void requireDerivative(UUID owner,UUID id,String purpose);
    // Call only after the publishing module authorizes its current public resource.
    Content derivative(UUID id);
    void remove(UUID user,UUID id,BooleanSupplier referenced);
}
