package com.omnexa.gawamo;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.Duration;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
@org.springframework.test.annotation.DirtiesContext(classMode=org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"management.server.port=0", "APP_ENV=test", "APP_PUBLIC_BASE_URL=http://localhost"})
class FoundationIT {
    private static final String RUNTIME = UUID.randomUUID().toString();
    private static final String MIGRATION = UUID.randomUUID().toString();

    private static DockerImageName databaseImage() {
        var compose = new YamlPropertiesFactoryBean();
        compose.setResources(new FileSystemResource("../../compose.yaml"));
        String image = compose.getObject().getProperty("services.db.image");
        assertThat(image).matches("gawamo-postgis@sha256:[a-f0-9]{64}");
        return DockerImageName.parse(image).asCompatibleSubstituteFor("postgres");
    }

    @Container
    static final PostgreSQLContainer postgres = database(RUNTIME, MIGRATION);

    static PostgreSQLContainer database(String runtime, String migration) {
        return new PostgreSQLContainer(databaseImage())
            .withImagePullPolicy(image -> false)
            .withCreateContainerCmdModifier(command -> command.withPlatform("linux/amd64"))
            .withDatabaseName("gawamo")
            .withUsername("postgres")
            .withPassword(UUID.randomUUID().toString())
            .withEnv("APP_DB_PASSWORD", runtime)
            .withEnv("APP_MIGRATION_PASSWORD", migration)
            .withCopyFileToContainer(MountableFile.forHostPath(
                    Path.of("../../infra/compose/20-roles.sql").toAbsolutePath().normalize()),
                    "/docker-entrypoint-initdb.d/20-roles.sql")
            .withStartupTimeout(Duration.ofMinutes(2));
    }

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry properties) {
        properties.add("APP_DB_URL", postgres::getJdbcUrl);
        properties.add("APP_DB_USER", () -> "gawamo_runtime");
        properties.add("APP_DB_PASSWORD", () -> RUNTIME);
        properties.add("APP_MIGRATION_USER", () -> "gawamo_migration");
        properties.add("APP_MIGRATION_PASSWORD", () -> MIGRATION);
    }

    @Autowired Environment environment;
    @Autowired JdbcTemplate jdbc;
    @Autowired Flyway flyway;

    @Test
    void validatesFreshMigrationAndRepeatRun() {
        flyway.validate();
        assertThat(flyway.info().applied()).extracting(migration -> migration.getVersion().getVersion())
                .containsExactly("1","2","3","4","5","6","7","8","9","10","11","12");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM catalog.categories",Integer.class)).isZero();
        assertThat(flyway.migrate().migrationsExecuted).isZero();
        assertThat(jdbc.queryForObject("show server_version_num", Integer.class)).isEqualTo(180007);
        assertThat(jdbc.queryForObject("select postgis_lib_version()", String.class)).isEqualTo("3.7.0");
        assertThat(jdbc.queryForObject("""
                select pg_get_userbyid(extowner) from pg_extension where extname = 'btree_gist'
                """, String.class)).isEqualTo("gawamo_migration");
    }

    @Test
    void migrationRoleCanBuildTheRequiredGistIndex() throws Exception {
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), "gawamo_migration", MIGRATION);
             var statement = connection.createStatement()) {
            connection.setAutoCommit(false);
            statement.execute("""
                    CREATE TABLE foundation.gist_check (
                        resource_id uuid, span tstzrange,
                        EXCLUDE USING gist (resource_id WITH =, span WITH &&)
                    )
                    """);
            connection.rollback();
        }
    }

    @Test
    void runtimeCannotInstallExtensionsOrModifyHistory() {
        assertThat(jdbc.queryForObject("select current_user", String.class)).isEqualTo("gawamo_runtime");
        assertThat(jdbc.queryForObject("""
                select has_database_privilege(current_database(), 'CREATE')
                    or has_schema_privilege('public', 'CREATE')
                    or has_schema_privilege('extensions', 'CREATE')
                    or has_schema_privilege('foundation', 'USAGE')
                    or exists (select 1 from pg_roles where rolname in ('gawamo_runtime', 'gawamo_migration')
                               and (rolsuper or rolcreaterole or rolcreatedb))
                """, Boolean.class)).isFalse();
    }

    @Test
    void probesArePrivateAndReportOnlyStatus() throws Exception {
        for (String probe : new String[] {"liveness", "readiness"}) {
            var response = get("local.management.port", "/actuator/health/" + probe);
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.body()).isEqualTo("{\"status\":\"UP\"}");
        }
        assertThat(get("local.management.port", "/actuator/env").statusCode()).isEqualTo(404);
        assertThat(get("local.server.port", "/actuator/health").statusCode()).isEqualTo(404);
    }

    @Test
    void missingResourceHasCorrelatedSafeProblem() throws Exception {
        var response = get("local.server.port", "/api/v1/missing?private=do-not-echo");
        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.headers().firstValue("Content-Type").orElseThrow()).startsWith("application/problem+json");
        String id = response.headers().firstValue("X-Request-ID").orElseThrow();
        UUID.fromString(id);
        var problem = JsonMapper.builder().build().readTree(response.body());
        assertThat(problem.get("code").asString()).isEqualTo("NOT_FOUND");
        assertThat(problem.get("requestId").asString()).isEqualTo(id);
        assertThat(response.body()).doesNotContain("do-not-echo", "trace", "exception");
    }

    @Test
    @Order(Integer.MAX_VALUE)
    void databaseOutageAffectsReadinessOnly() throws Exception {
        // This class owns the disposable database. Run last so other cases see it online.
        postgres.stop();
        var readiness = get("local.management.port", "/actuator/health/readiness");
        assertThat(readiness.statusCode()).isEqualTo(503);
        assertThat(readiness.body()).isEqualTo("{\"status\":\"DOWN\"}");
        assertThat(get("local.management.port", "/actuator/health/liveness").statusCode()).isEqualTo(200);
    }

    private HttpResponse<String> get(String portProperty, String path) throws Exception {
        String port = environment.getRequiredProperty(portProperty);
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .header("X-Request-ID", "untrusted")
                .timeout(Duration.ofSeconds(10)).build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }
}
