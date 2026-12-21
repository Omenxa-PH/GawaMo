package com.omnexa.gawamo.identity.internal;

import org.springframework.context.annotation.*;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.core.env.Environment;
import com.omnexa.gawamo.shared.security.Secrets.Vault;

@Configuration
class IdentityConfig {
    @Bean PasswordEncoder passwords() { return new Argon2PasswordEncoder(16,32,1,19456,3); }

    @Bean Vault mailVault(Environment env) {
        String key = env.getProperty("APP_MAIL_KEY","");
        if (!key.isBlank() && key.equals(env.getProperty("APP_MFA_KEY"))) throw new IllegalStateException("Separate keys required");
        return new Vault(key);
    }

    @Bean Vault mfaVault(Environment env) { return new Vault(env.getProperty("APP_MFA_KEY","")); }
}
