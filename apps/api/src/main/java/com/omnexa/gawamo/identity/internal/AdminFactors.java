package com.omnexa.gawamo.identity.internal;

import java.util.Arrays;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import com.omnexa.gawamo.shared.security.Secrets.Vault;
import com.omnexa.gawamo.shared.web.Failure;

@Service
class AdminFactors {
    private final JdbcTemplate db;
    private final Vault vault;

    AdminFactors(JdbcTemplate db, @Qualifier("mfaVault") Vault vault) {
        this.db = db;
        this.vault = vault;
    }

    // Existing sessions must fail closed after key loss or factor removal as well.
    void requireAvailable(UUID user) {
        Arrays.fill(open(user, false), (byte) 0);
    }

    byte[] open(UUID user, boolean lock) {
        byte[] sealed = db.query("SELECT ciphertext FROM identity.admin_factors WHERE user_id=?" +
                (lock ? " FOR UPDATE" : ""), (r, n) -> r.getBytes(1), user)
                .stream().findFirst().orElseThrow(Failure::unavailable);
        return vault.open(user, sealed);
    }
}
