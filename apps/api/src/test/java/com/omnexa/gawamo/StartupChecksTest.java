package com.omnexa.gawamo;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StartupChecksTest {
    private final MockEnvironment env = new MockEnvironment()
            .withProperty("app.env", "local")
            .withProperty("app.public-base-url", "http://127.0.0.1:3000")
            .withProperty("app.session-cookie-secure", "false")
            .withProperty("app.online-payments-enabled", "false")
            .withProperty("spring.datasource.url", "jdbc:postgresql://localhost/gawamo")
            .withProperty("spring.flyway.url", "jdbc:postgresql://localhost/gawamo")
            .withProperty("spring.datasource.username", "gawamo_runtime")
            .withProperty("spring.flyway.user", "gawamo_migration")
            .withProperty("spring.datasource.password", UUID.randomUUID().toString())
            .withProperty("spring.flyway.password", UUID.randomUUID().toString());

    @Test
    void acceptsLocalAndSecureDeploymentOrigins() {
        StartupChecks.validate(env);
        StartupChecks.validate(env.withProperty("app.env", "prod")
                .withProperty("app.public-base-url", "https://example.test")
                .withProperty("app.session-cookie-secure", "true"));
    }

    @ParameterizedTest
    @CsvSource({
        "app.env,prod",
        "app.env,unknown",
        "app.public-base-url,http://example.test",
        "app.online-payments-enabled,true",
        "app.online-payments-enabled,invalid",
        "spring.datasource.password,''",
        "spring.flyway.user,gawamo_runtime",
        "spring.flyway.url,jdbc:postgresql://localhost/other"
    })
    void failsClosedBeforeConnecting(String key, String value) {
        env.setProperty(key, value);
        assertThatThrownBy(() -> StartupChecks.validate(env)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void rejectsReusedPasswordsWithoutPrintingThem() {
        String password = env.getRequiredProperty("spring.datasource.password");
        env.setProperty("spring.flyway.password", password);
        assertThatThrownBy(() -> StartupChecks.validate(env))
                .isInstanceOf(IllegalStateException.class).hasMessageNotContaining(password);
    }

    @Test
    void usesUtcClock() {
        assertThat(new GawaMoApplication().clock().getZone()).isEqualTo(java.time.ZoneOffset.UTC);
    }
}
