package com.omnexa.gawamo.shared;

import java.util.UUID;
import java.util.function.BooleanSupplier;

public interface PrivateAssets {
    record Asset(UUID id,String scanStatus,String mediaType,long byteSize) {}
    record Content(String mediaType,byte[] data) {}
    Asset upload(UUID owner,String purpose,String type,byte[] bytes);
    Asset status(UUID user,UUID id,boolean reviewer);
    Content read(UUID user,UUID id,boolean reviewer);
    void requireClean(UUID owner,UUID id,String purpose);
    void remove(UUID user,UUID id,BooleanSupplier referenced);
}
