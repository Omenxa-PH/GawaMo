package com.omnexa.gawamo.shared.security;

import java.nio.ByteBuffer;
import java.security.*;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import static java.nio.charset.StandardCharsets.UTF_8;
import static com.omnexa.gawamo.shared.web.Failure.unavailable;

public final class Secrets {
    private static final SecureRandom RANDOM = new SecureRandom();
    private Secrets() {}

    public static byte[] random(int length) {
        byte[] value = new byte[length];
        RANDOM.nextBytes(value);
        return value;
    }

    public static String token() { return Base64.getUrlEncoder().withoutPadding().encodeToString(random(32)); }
    public static byte[] hash(String value) { return hash(value.getBytes(UTF_8)); }
    public static byte[] hash(byte[] value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public static final class Vault {
        private final SecretKeySpec key;
        public Vault(String encoded) {
            byte[] bytes = encoded.isBlank() ? null : Base64.getDecoder().decode(encoded);
            if (bytes != null && bytes.length != 32) throw new IllegalStateException("Invalid encryption key length");
            key = bytes == null ? null : new SecretKeySpec(bytes, "AES");
        }

        public byte[] seal(UUID id, byte[] clear) {
            byte[] nonce = random(12);
            byte[] encrypted = crypt(Cipher.ENCRYPT_MODE, id, nonce, clear);
            return ByteBuffer.allocate(12 + encrypted.length).put(nonce).put(encrypted).array();
        }

        public byte[] open(UUID id, byte[] encrypted) {
            if (encrypted == null || encrypted.length < 28) throw unavailable();
            return crypt(Cipher.DECRYPT_MODE, id, java.util.Arrays.copyOf(encrypted, 12),
                    java.util.Arrays.copyOfRange(encrypted, 12, encrypted.length));
        }

        private byte[] crypt(int mode, UUID id, byte[] nonce, byte[] input) {
            if (key == null) throw unavailable();
            try {
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(mode, key, new GCMParameterSpec(128, nonce));
                cipher.updateAAD(id.toString().getBytes(UTF_8));
                return cipher.doFinal(input);
            } catch (GeneralSecurityException error) {
                throw unavailable();
            }
        }
    }
}
