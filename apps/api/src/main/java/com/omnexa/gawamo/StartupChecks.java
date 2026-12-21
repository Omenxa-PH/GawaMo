package com.omnexa.gawamo;

import java.net.URI;
import java.util.Set;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.core.env.Environment;
import org.springframework.context.EnvironmentAware;

// Validate before the DataSource or Flyway can connect. Diagnostics only identify keys.
final class StartupChecks implements BeanFactoryPostProcessor, EnvironmentAware {
    private Environment environment;

    @Override
    public void setEnvironment(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void postProcessBeanFactory(ConfigurableListableBeanFactory factory) {
        validate(environment);
    }

    static void validate(Environment env) {
        String stage = required(env, "app.env");
        if (!Set.of("local", "test", "staging", "prod").contains(stage)) {
            throw new IllegalStateException("Invalid APP_ENV");
        }
        boolean deployed = stage.equals("staging") || stage.equals("prod");
        URI origin;
        try {
            origin = URI.create(required(env, "app.public-base-url"));
        } catch (IllegalArgumentException invalid) {
            throw new IllegalStateException("Invalid APP_PUBLIC_BASE_URL origin");
        }
        if (origin.getHost() == null || origin.getUserInfo() != null || origin.getQuery() != null
                || origin.getFragment() != null || !origin.getPath().isEmpty()
                || !("http".equals(origin.getScheme()) || "https".equals(origin.getScheme()))
                || deployed && !"https".equals(origin.getScheme())) {
            throw new IllegalStateException("Invalid APP_PUBLIC_BASE_URL origin");
        }
        if (!flag(env, "app.session-cookie-secure")
                && (deployed || !Set.of("localhost", "127.0.0.1", "[::1]").contains(origin.getHost()))) {
            throw new IllegalStateException("Secure session cookies required");
        }
        if (flag(env, "app.online-payments-enabled")) {
            throw new IllegalStateException("Online payments are disabled for the pilot");
        }
        String url = required(env, "spring.datasource.url");
        if (!url.startsWith("jdbc:postgresql://") || url.contains("@")
                || url.matches("(?i).*[?&](user|password)=.*")
                || !url.equals(required(env, "spring.flyway.url"))) {
            throw new IllegalStateException("Expected one PostgreSQL database");
        }
        if (required(env, "spring.datasource.username").equals(required(env, "spring.flyway.user"))
                || required(env, "spring.datasource.password").equals(required(env, "spring.flyway.password"))) {
            throw new IllegalStateException("Separate migration and runtime credentials required");
        }
    }

    private static String required(Environment env, String key) {
        String value = env.getRequiredProperty(key);
        if (value.isBlank()) {
            throw new IllegalStateException("Missing configuration for " + key);
        }
        return value;
    }

    private static boolean flag(Environment env, String key) {
        return switch (required(env, key)) {
            case "true" -> true;
            case "false" -> false;
            default -> throw new IllegalStateException("Expected true or false for " + key);
        };
    }
}
