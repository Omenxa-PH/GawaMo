package com.omnexa.gawamo;

import java.awt.image.BufferedImage;
import java.io.*;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.transaction.support.TransactionTemplate;
import com.omnexa.gawamo.messaging.internal.DeliveryFixture;
import java.net.http.*;
import java.time.*;
import java.util.*;
import javax.crypto.spec.SecretKeySpec;
import javax.imageio.ImageIO;
import com.eatthepath.otp.TimeBasedOneTimePasswordGenerator;
import com.omnexa.gawamo.identity.api.MailTokens;
import com.omnexa.gawamo.shared.security.Secrets;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.*;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import static java.nio.charset.StandardCharsets.*;
import static org.assertj.core.api.Assertions.*;

@Testcontainers
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.DEFINED_PORT,properties={
        "server.port=${booking.browser.port:0}","app.booking.worker-enabled=false","APP_ENV=test",
        "APP_PUBLIC_BASE_URL=http://127.0.0.1:${booking.browser.web.port:3175}","management.server.port=0","APP_SESSION_COOKIE_SECURE=false","APP_OUTBOX_ENABLED=false",
        "app.cash.worker-enabled=false"})
class IdentityIT {
    static final String ORIGIN="http://127.0.0.1:"+System.getProperty("booking.browser.web.port","3175");
    private static final String RUNTIME=Secrets.token(), MIGRATION=Secrets.token(), STORE=Secrets.token();
    private static final String MFA_KEY=Base64.getEncoder().encodeToString(Secrets.random(32));
    private static final String MAIL_KEY=Base64.getEncoder().encodeToString(Secrets.random(32));
    static final String AREA="9df84037-c0da-47f2-b369-f1280eaa142e";
    private static final String PASSWORD=Secrets.token();

    private static String image(String service) {
        var yaml=new YamlPropertiesFactoryBean();
        yaml.setResources(new FileSystemResource("../../infra/compose/identity.yaml"));
        return yaml.getObject().getProperty("services."+service+".image");
    }

    @Container static final PostgreSQLContainer postgres=FoundationIT.database(RUNTIME,MIGRATION);
    @Container static final GenericContainer<?> objects=new GenericContainer<>(image("objects"))
            .withImagePullPolicy(image -> false).withCreateContainerCmdModifier(c -> c.withPlatform("linux/amd64"))
            .withEnv("RUSTFS_ACCESS_KEY","synthetic").withEnv("RUSTFS_VOLUMES","/data")
            .withEnv("RUSTFS_REGION","ap-southeast-1").withEnv("RUSTFS_CHECK_UPDATE","false")
            .withEnv("RUSTFS_SECRET_KEY",STORE).withExposedPorts(9000);
    @Container static final GenericContainer<?> scanner=new GenericContainer<>(image("scanner"))
            .withImagePullPolicy(image -> false).withCreateContainerCmdModifier(c -> c.withPlatform("linux/amd64"))
            .withEnv("CLAMAV_NO_FRESHCLAMD","true").withExposedPorts(3310)
            .waitingFor(Wait.forLogMessage(".*socket found, clamd started.*\\n",1).withStartupTimeout(Duration.ofMinutes(3)));

    @DynamicPropertySource
    static void config(DynamicPropertyRegistry p) {
        var v1=Flyway.configure().dataSource(postgres.getJdbcUrl(),"gawamo_migration",MIGRATION)
                .defaultSchema("foundation").target("1").load();
        assertThat(v1.migrate().migrationsExecuted).isEqualTo(1);
        var v3=Flyway.configure().dataSource(postgres.getJdbcUrl(),"gawamo_migration",MIGRATION)
                .defaultSchema("foundation").target("3").load();
        assertThat(v3.migrate().migrationsExecuted).isEqualTo(2);
        var v4=Flyway.configure().dataSource(postgres.getJdbcUrl(),"gawamo_migration",MIGRATION)
                .defaultSchema("foundation").target("4").load();
        assertThat(v4.migrate().migrationsExecuted).isEqualTo(1);
        var v5=Flyway.configure().dataSource(postgres.getJdbcUrl(),"gawamo_migration",MIGRATION)
            .defaultSchema("foundation").target("5").load();
        assertThat(v5.migrate().migrationsExecuted).isEqualTo(1);
        var v6=Flyway.configure().dataSource(postgres.getJdbcUrl(),"gawamo_migration",MIGRATION)
            .defaultSchema("foundation").target("6").load();
        assertThat(v6.migrate().migrationsExecuted).isEqualTo(1);
        var v10=Flyway.configure().dataSource(postgres.getJdbcUrl(),"gawamo_migration",MIGRATION)
            .defaultSchema("foundation").target("10").load();
        assertThat(v10.migrate().migrationsExecuted).isEqualTo(4);
        var v11=Flyway.configure().dataSource(postgres.getJdbcUrl(),"gawamo_migration",MIGRATION)
            .defaultSchema("foundation").target("11").load();
        assertThat(v11.migrate().migrationsExecuted).isEqualTo(1);
        p.add("APP_DB_URL",postgres::getJdbcUrl);
        p.add("APP_DB_USER",() -> "gawamo_runtime");
        p.add("APP_DB_PASSWORD",() -> RUNTIME);
        p.add("APP_MIGRATION_USER",() -> "gawamo_migration");
        p.add("APP_MIGRATION_PASSWORD",() -> MIGRATION);
        p.add("APP_MAIL_KEY",() -> MAIL_KEY);
        p.add("APP_MFA_KEY",() -> MFA_KEY);
        p.add("APP_OBJECT_USER",() -> "synthetic");
        p.add("APP_OBJECT_PASSWORD",() -> STORE);
        p.add("APP_OBJECT_PORT",() -> objects.getMappedPort(9000));
        p.add("APP_SCAN_PORT",() -> scanner.getMappedPort(3310));
    }

    @org.springframework.test.context.bean.override.convention.TestBean(name="clock")
    Clock testClock;
    ScenarioClock time() { return (ScenarioClock) testClock; }
    static Clock clock() { return new ScenarioClock(); }
    @AfterEach void restoreTime() { time().reset(); }

    @Autowired Environment env;
    @Autowired JsonMapper json;
    @Autowired JdbcTemplate db;
    @Autowired PasswordEncoder passwords;
    @Autowired MailTokens tokens;
    @Autowired Flyway flyway;
    @Autowired TransactionTemplate tx;
    @Autowired org.springframework.context.ApplicationContext context;

    JdbcTemplate owner() {
        return new JdbcTemplate(new DriverManagerDataSource(postgres.getJdbcUrl(),"gawamo_migration",MIGRATION));
    }

    private String scenario;

    @AfterAll
    static void contractEvidence() throws IOException { IdentityContract.writeEvidence(); }

    @BeforeEach
    void startWithFreshPeerBudgets(TestInfo test) {
        scenario=test.getTestMethod().orElseThrow().getName();
        // Every scenario shares the loopback peer. Keep peer throttling active within each scenario.
        for (String scope:List.of("auth-ip","bootstrap","upload-ip","catalog-search")) {
            db.update("UPDATE identity.rate_limits SET expires_at=now() WHERE bucket=?",Secrets.hash(scope+":127.0.0.1"));
        }
    }

    class Browser {
        final HttpClient client=HttpClient.newHttpClient();
        String cookie="";
        String csrf="";
        String email=UUID.randomUUID()+"@example.test";
        String uri="/api/v1";
        HttpResponse<byte[]> raw(String method,String path,String type,byte[] body,String origin,String token,UUID key) throws Exception {
            var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+env.getProperty("local.server.port")+uri+path))
                    .timeout(Duration.ofSeconds(30)).method(method,HttpRequest.BodyPublishers.ofByteArray(body));
            if (!cookie.isEmpty()) request.header("Cookie",cookie);
            if (origin!=null) request.header("Origin",origin);
            if (token!=null) request.header("X-CSRF-Token",token);
            if (type!=null) request.header("Content-Type",type);
            if (key!=null) request.header("Idempotency-Key",key.toString());
            var response=client.send(request.build(),HttpResponse.BodyHandlers.ofByteArray());
            response.headers().firstValue("Set-Cookie").ifPresent(value -> {
                assertThat(value).contains("HttpOnly","SameSite=Lax","Path=/").doesNotContain("Domain=");
                cookie=value.split(";")[0];
            });
            assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
            IdentityContract.check(method,path,"application/json".equals(type) ? body : new byte[0],
                    response.statusCode(),response.body(),response.headers().firstValue("Content-Type").orElse(""));
            return response;
        }
        void expectStatus(HttpResponse<byte[]> response,int code) {
            assertThat(response.statusCode()).as("%s %s",response.request().method(),response.request().uri().getPath()).isEqualTo(code);
            IdentityContract.verified(scenario,response.request().method(),response.request().uri().getPath().substring(uri.length()),code);
        }
        JsonNode expect(HttpResponse<byte[]> response,int code) {
            expectStatus(response,code);
            if (code==204) return null;
            JsonNode body=json.readTree(response.body());
            if (code>=400) {
                assertThat(response.headers().firstValue("Content-Type").orElse("")).startsWith("application/problem+json");
                assertThat(body.path("requestId").asString()).isEqualTo(response.headers().firstValue("X-Request-ID").orElseThrow());
            }
            return body;
        }
        JsonNode get(String path,int code) throws Exception {
            return expect(raw("GET",path,null,new byte[0],null,null,null),code);
        }
        void bootstrap() throws Exception { csrf=get("/auth/csrf",200).get("csrfToken").asString(); }
        JsonNode write(String method,String path,Object data,UUID key,int status) throws Exception {
            bootstrap();
            return expect(raw(method,path,"application/json",data==null?new byte[0]:json.writeValueAsBytes(data),
                    ORIGIN,csrf,key),status);
        }
        JsonNode post(String path,Object data,int status) throws Exception {
            return write("POST",path,data,UUID.randomUUID(),status);
        }
        String register() throws Exception {
            post("/auth/register",Map.of("email",email,"password",PASSWORD,"displayName","Synthetic",
                    "termsVersion","local-v1","privacyNoticeVersion","local-v1"),202);
            return link("VERIFY_EMAIL");
        }
        String link(String purpose) {
            UUID id=db.queryForObject("""
                    SELECT t.id FROM identity.one_time_tokens t JOIN identity.users u ON u.id=t.user_id
                    WHERE u.email_normalized=? AND t.purpose=? AND t.consumed_at IS NULL
                    """,UUID.class,email,purpose);
            String token=tokens.read(id).orElseThrow().token();
            assertThat(db.queryForObject("SELECT payload_json::text FROM messaging.outbox WHERE aggregate_id=?",String.class,id))
                    .contains(id.toString()).doesNotContain(token,email);
            assertThat(db.queryForObject("SELECT token_hash FROM identity.one_time_tokens WHERE id=?",byte[].class,id))
                    .isEqualTo(Secrets.hash(token));
            return token;
        }
        void login() throws Exception {
            String previous=cookie;
            post("/auth/login",Map.of("email",email,"password",PASSWORD),200);
            assertThat(cookie).isNotEqualTo(previous);
        }
        Browser active() throws Exception {
            post("/auth/verify-email",Map.of("token",register()),204);
            login();
            return this;
        }
        JsonNode upload(byte[] bytes,String type,String purpose,int status) throws Exception {
            bootstrap();
            var parts=new ByteArrayOutputStream();
            parts.write(("--part\r\nContent-Disposition: form-data; name=\"purpose\"\r\n\r\n"+purpose+
                    "\r\n--part\r\nContent-Disposition: form-data; name=\"file\"; filename=\"sample.png\"\r\nContent-Type: "+
                    type+"\r\n\r\n").getBytes(US_ASCII));
            parts.write(bytes);
            parts.write("\r\n--part--\r\n".getBytes(US_ASCII));
            return expect(raw("POST","/assets","multipart/form-data; boundary=part",parts.toByteArray(),
                    ORIGIN,csrf,null),status);
        }
    }

    @Test @Order(1)
    void upgradeSessionCsrfTokensThrottleAndRevocation() throws Exception {
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("12");
        assertThat(flyway.migrate().migrationsExecuted).isZero();
        var b=new Browser();
        b.bootstrap();
        var areas=b.get("/areas",200).get("items");
        assertThat(areas.size()).isEqualTo(1);
        assertThat(areas.get(0).get("id").asString()).isEqualTo(AREA);
        assertThat(db.queryForObject("SELECT count(*) FROM providers.profiles",Integer.class)).isZero();
        b.get("/areas?cursor=invalid",400);
        b.get("/me",401);
        for (String origin:List.of(ORIGIN,"https://other.test")) {
            var res=b.raw("POST","/auth/login","application/json","{}".getBytes(),origin,
                    origin.equals(ORIGIN)?null:b.csrf,null);
            assertThat(b.expect(res,403).get("code").asString()).isEqualTo("CSRF_INVALID");
        }
        b.expect(b.raw("POST","/auth/login","application/json","{}".getBytes(),ORIGIN,Secrets.token(),null),403);
        String first=b.register();
        String beforeLogin=b.cookie;
        assertThat(db.queryForObject("SELECT count(*) FROM identity.sessions WHERE token_hash=? AND csrf_token_hash=?",
                Integer.class,Secrets.hash(beforeLogin.split("=")[1]),Secrets.hash(b.csrf))).isEqualTo(1);
        b.login();
        b.get("/me/addresses",403);
        var preAuth=new Browser();
        preAuth.cookie=beforeLogin;
        preAuth.get("/me",401);
        b.post("/auth/logout",null,204);
        b.get("/me",401);
        db.update("UPDATE identity.one_time_tokens SET expires_at=now()-interval '1 day' WHERE purpose='VERIFY_EMAIL'");
        b.post("/auth/verify-email",Map.of("token",first),400);
        b.post("/auth/resend-verification",Map.of("email",b.email),202);
        var verify=Map.of("token",b.link("VERIFY_EMAIL"));
        b.post("/auth/verify-email",verify,204);
        b.post("/auth/verify-email",verify,400);
        b.login();
        b.write("PATCH","/me",Map.of("displayName","Edited","expectedVersion",1,"role","ADMIN_OPS"),null,400);
        b.write("PATCH","/me",Map.of("displayName","Edited","expectedVersion",1),null,200);
        b.write("PATCH","/me",Map.of("displayName","Edited","expectedVersion",1),null,409);
        var other=new Browser();
        other.email=b.email;
        other.login();
        var unknown=b.post("/auth/forgot-password",Map.of("email","unknown@example.test"),202);
        assertThat(b.post("/auth/forgot-password",Map.of("email",b.email),202)).isEqualTo(unknown);
        var expired=Map.of("token",b.link("RESET_PASSWORD"),"newPassword",Secrets.token());
        db.update("UPDATE identity.one_time_tokens SET expires_at=now() WHERE purpose='RESET_PASSWORD'");
        b.post("/auth/reset-password",expired,400);
        b.post("/auth/forgot-password",Map.of("email",b.email),202);
        var reset=Map.of("token",b.link("RESET_PASSWORD"),"newPassword",Secrets.token());
        b.post("/auth/reset-password",reset,204);
        other.get("/me",401);
        b.get("/me",401);
        b.post("/auth/reset-password",reset,400);
        for (int i=0;i<4;i++) b.post("/auth/forgot-password",Map.of("email","unknown@example.test"),i==3?429:202);
    }

    @Test @Order(2)
    void accountOwnershipVersionAndIdempotency() throws Exception {
        var b=new Browser().active();
        var other=new Browser().active();
        var address=Map.of("label","Test","line1","Synthetic only","areaId",AREA);
        String id=b.post("/me/addresses",address,201).get("id").asString();
        assertThat(other.get("/me/addresses",200).get("items").size()).isZero();
        other.write("DELETE","/me/addresses/"+id+"?expectedVersion=0",null,null,404);
        b.write("DELETE","/me/addresses/"+id+"?expectedVersion=1",null,null,409);
        var edit=Map.of("label","Updated","line1","Synthetic only","areaId",AREA,"expectedVersion",0);
        other.write("PATCH","/me/addresses/"+id,edit,null,404);
        b.write("PATCH","/me/addresses/"+id,edit,null,200);
        b.write("DELETE","/me/addresses/"+id+"?expectedVersion=1",null,null,204);
        var key=UUID.randomUUID();
        var body=Map.of("kind","DEACTIVATION");
        String path="/me/privacy-requests";
        assertThat(b.write("POST",path,body,key,201)).isEqualTo(b.write("POST",path,body,key,201));
        b.write("POST",path,Map.of("kind","DELETION"),key,409);
        assertThat(b.get(path,200).get("items").size()).isEqualTo(1);
        assertThat(other.get(path,200).get("items").size()).isZero();
        owner().update("UPDATE identity.users SET status='DISABLED' WHERE email_normalized=?",other.email);
        other.get("/me",401);
        owner().update("UPDATE identity.users SET status='ACTIVE' WHERE email_normalized=?",other.email);
        other.get("/me",401);
    }

    @Test
    void registeredApiMatchesContract() {
        IdentityContract.verifyRoutes(context.getBean("requestMappingHandlerMapping",
                org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping.class));
    }

    @Test @Order(31)
    void retentionDryRun() { RetentionDryRun.verify(this); }

    @Test @Order(5)
    void privacyHold() throws Exception { new BookingChecks(this).privacyHold(); }

    @Test @Order(30)
    void privacyOperations() throws Exception {
        var customer=new Browser().active();
        var operator=admin("ADMIN_PRIVACY");
        var colleague=admin("ADMIN_PRIVACY");
        String queue="/admin/privacy-requests";
        for (String kind:List.of("ACCESS","CORRECTION","DELETION","DEACTIVATION")) {
            String reference=customer.post("/me/privacy-requests",Map.of("kind",kind,"description","Private sample"),201)
                    .get("id").asString();
            String path=queue+"/"+reference;
            customer.get(queue,403);
            assertThat(operator.get(queue,200).toString()).contains(reference).doesNotContain("Private sample",customer.email);
            operator.get(path,404);
            operator.post(path+"/claim",Map.of("expectedVersion",0),200);
            colleague.get(path,404);
            assertThat(operator.get(path,200).get("description").asString()).isEqualTo("Private sample");
            String outcome=switch (kind) {
                case "DELETION" -> "PRESERVED";
                case "DEACTIVATION" -> "DEACTIVATED";
                default -> "HANDOFF";
            };
            var body=Map.of("expectedVersion",1,"outcome",outcome,"reason","Reviewed synthetic case");
            UUID key=UUID.randomUUID();
            colleague.post(path+"/resolve",body,404);
            var resolved=operator.write("POST",path+"/resolve",body,key,200);
            assertThat(resolved.get("status").asString()).isEqualTo("RESOLVED");
            assertThat(operator.write("POST",path+"/resolve",body,key,200)).isEqualTo(resolved);
            operator.get(path,404);
            assertThat(owner().queryForObject("SELECT count(*) FROM operations.audit_log WHERE target_id=? AND action='PRIVACY_RESOLVED'",
                    Integer.class,UUID.fromString(reference))).isOne();
            if (!kind.equals("DEACTIVATION")) assertThat(customer.get("/me/privacy-requests",200).toString())
                    .contains("RESOLVED").doesNotContain("Private sample",outcome);
        }
        customer.get("/me",401);
    }

        @Test @Order(5)
        void redactedAuditSearch() throws Exception {
        String route="/admin/audit";
        new Browser().get(route,401);
        new Browser().active().get(route,403);
        admin("ADMIN_SUPPORT").get(route,403);
        var auditor=admin("ADMIN_AUDITOR");
        var staff=owner();
        UUID actor=staff.queryForObject("SELECT id FROM identity.users WHERE email_normalized=?",UUID.class,auditor.email);
        UUID target=UUID.randomUUID();
        for (int index=1;index<=3;index++) {
            staff.update("""
                INSERT INTO operations.audit_log(id,actor_user_id,action,target_type,target_id,request_id,reason,occurred_at)
                VALUES(?,?,'SAMPLE_READ','SAMPLE',?,?,'Private sample',?)
                """,new UUID(0,index),actor,target,UUID.randomUUID(),
                OffsetDateTime.parse(index==3?"2026-01-02T00:00:00Z":"2026-01-01T00:00:00Z"));
        }
        String filters=route+"?action=SAMPLE_READ&targetId="+target+"&from=2026-01-01T00:00:00Z&to=2026-01-02T00:00:00Z&limit=1";
        var first=auditor.get(filters,200);
        var item=first.at("/items/0");
        assertThat(item.propertyNames()).containsExactlyInAnyOrder("id","occurredAt","action","targetType");
        assertThat(item.get("id").asString()).isEqualTo(new UUID(0,2).toString());
        assertThat(item.get("action").asString()).isEqualTo("SAMPLE_READ");
        var second=auditor.get(filters+"&cursor="+first.get("nextCursor").asString(),200);
        assertThat(second.at("/items/0/id").asString()).isEqualTo(new UUID(0,1).toString());
        assertThat(second.get("nextCursor").isNull()).isTrue();
        assertThat(auditor.get(route+"?targetId="+UUID.randomUUID(),200).get("items").size()).isZero();
        assertThat(auditor.get(route+"?action=SAMPLE",200).get("items").size()).isZero();
        assertThat(auditor.get(route+"?action=SAMPLE_READ&from=2026-01-02T00:00:00Z",200).get("items").size()).isOne();
        for (String query:List.of("limit=51","action=ONE&action=TWO","unknown=value","cursor=bad",
            "from=2026-01-02T00:00:00Z&to=2026-01-02T00:00:00Z")) auditor.get(route+"?"+query,400);
        assertThat(staff.queryForObject("""
            SELECT count(*) FROM operations.audit_log WHERE actor_user_id=? AND action='AUDIT_SEARCH'
            AND target_id=actor_user_id AND reason IS NULL AND metadata_redacted='{}'::jsonb
            """,Integer.class,actor)).isEqualTo(5);
        }

        Browser admin(String role) throws Exception {
        Browser b=new Browser();
        UUID user=UUID.randomUUID();
        byte[] secret=Secrets.random(20);
        var staff=owner();
        staff.update("""
                INSERT INTO identity.users(id,email_normalized,password_hash,display_name,status,email_verified_at,terms_version,privacy_notice_version)
                VALUES(?,?,?,'Synthetic staff','ACTIVE',now(),'local-v1','local-v1')
                """,user,b.email,passwords.encode(PASSWORD));
        staff.update("INSERT INTO identity.user_roles(user_id,role) VALUES(?,?)",user,role);
        staff.update("INSERT INTO identity.admin_factors(user_id,ciphertext,last_step) VALUES(?,?,-1)",user,
                new Secrets.Vault(MFA_KEY).seal(user,secret));
        b.login();
        b.get("/admin/verifications",403);
        if (role.equals("ADMIN_AUDITOR")) b.get("/admin/audit",403);
        var bad=b.post("/auth/admin-mfa/challenge",null,200);
        var badInput=Map.of("challengeId",bad.get("challengeId").asString(),"code","invalid");
        b.post("/auth/admin-mfa/verify",badInput,403);
        assertThat(db.queryForObject("SELECT consumed_at IS NOT NULL FROM identity.mfa_challenges WHERE id=?",
                Boolean.class,UUID.fromString(badInput.get("challengeId")))).isTrue();
        var challenge=b.post("/auth/admin-mfa/challenge",null,200);
        var previous=b.cookie;
        if (time().instant().getEpochSecond()%30 == 29) Thread.sleep(1100);
        String code=new TimeBasedOneTimePasswordGenerator().generateOneTimePasswordString(
            new SecretKeySpec(secret,"HmacSHA1"),time().instant(),Locale.ROOT);
        var answer=Map.of("challengeId",challenge.get("challengeId").asString(),"code",code);
        b.post("/auth/admin-mfa/verify",answer,200);
        assertThat(b.cookie).isNotEqualTo(previous);
        b.post("/auth/admin-mfa/verify",answer,403);
        // A new login and challenge must not make a previously accepted time step usable.
        Browser replay=new Browser();
        replay.email=b.email;
        replay.login();
        var second=replay.post("/auth/admin-mfa/challenge",null,200);
        replay.post("/auth/admin-mfa/verify",Map.of("challengeId",second.get("challengeId").asString(),"code",code),403);
        replay.get("/admin/verifications",403);
        return b;
    }

    private static byte[] sample() throws Exception {
        var out=new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(8,8,BufferedImage.TYPE_INT_RGB),"png",out);
        return out.toByteArray();
    }

    private static byte[] syntheticPdf(String stream) {
        var pdf=new StringBuilder("%PDF-1.4\n");
        var offsets=new StringBuilder("xref\n0 5\n0000000000 65535 f \n");
        int n=0;
        for (String item:List.of("<< /Type /Catalog /Pages 2 0 R >>",
                "<< /Type /Pages /Count 1 /Kids [3 0 R] >>",
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 100 100] /Contents 4 0 R >>",
                "<< /Length "+stream.length()+" >>\nstream\n"+stream+"\nendstream")) {
            offsets.append(String.format(Locale.ROOT,"%010d 00000 n \n",pdf.length()));
            pdf.append(++n).append(" 0 obj\n").append(item).append("\nendobj\n");
        }
        int start=pdf.length();
        return pdf.append(offsets).append("trailer\n<< /Size 5 /Root 1 0 R >>\nstartxref\n")
                .append(start).append("\n%%EOF").toString().getBytes(US_ASCII);
    }

    @Test @Order(3)
    void cleanPrivateEvidenceDecisionsAndSuspension() throws Exception {
        var b=new Browser().active();
        var other=new Browser().active();
        var profile=b.post("/providers/me/profile",Map.of("publicName","Sample","bio","Test","areaIds",List.of(AREA)),201);
        String provider=profile.get("id").asString();
        b.upload("not a file".getBytes(),"image/png","VERIFICATION",415);
        b.upload("%PDF-1.7\nstartxref\n0\n%%EOF".getBytes(US_ASCII),"application/pdf","VERIFICATION",415);
        b.upload(syntheticPdf("/OpenAction"),"application/pdf","VERIFICATION",415);
        b.upload(Arrays.copyOf(sample(),sample().length+1),"image/png","VERIFICATION",415);
        assertThat(b.upload(syntheticPdf("q Q"),"application/pdf","VERIFICATION",201).get("scanStatus").asString())
                .isEqualTo("CLEAN");
        b.upload(sample(),"image/png","DISPUTE",400);
        var photo=b.upload(sample(),"image/png","PROFILE",201);
        String photoId=photo.get("id").asString();
        b.post("/providers/me/applications",Map.of("documents",List.of(Map.of("assetId",photoId,
                "documentType","SYNTHETIC_ID","expiresOn","2038-01-01"))),404);
        b.get("/assets/"+photoId+"/status",200);
        b.write("DELETE","/assets/"+photoId,null,null,204);
        b.get("/assets/"+photoId,404);
        b.upload(sample(),"image/jpeg","VERIFICATION",415);
        // Harmless EICAR anti-malware test string inside a synthetic PDF stream.
        String marker="X5O!P%@AP[4"+(char)92+"PZX54(P^)7CC)7}$EICAR-STANDARD-ANTIVIRUS-TEST-FILE!$H+H*";
        byte[] infected=syntheticPdf(marker);
        var rejected=b.upload(infected,"application/pdf","VERIFICATION",201);
        assertThat(rejected.get("scanStatus").asString()).isEqualTo("REJECTED");
        b.get("/assets/"+rejected.get("id").asString(),404);
        b.upload(new byte[10485761],"image/png","VERIFICATION",413);
        JsonNode file=b.upload(sample(),"image/png","VERIFICATION",201);
        assertThat(file.get("scanStatus").asString()).isEqualTo("CLEAN");
        String asset=file.get("id").asString();
        other.get("/assets/"+asset,404);
        other.get("/assets/"+asset+"/status",404);
        var doc=Map.of("assetId",asset,"documentType","SYNTHETIC_ID","expiresOn",LocalDate.now().plusYears(1).toString());
        var verifier=admin("ADMIN_VERIFIER");
        var ops=admin("ADMIN_OPS");
        verifier.get("/admin/providers",403);
        ops.get("/admin/verifications",403);
        String apps="/providers/me/applications";
        var foreign=other.post("/providers/me/profile",Map.of("publicName","Other","bio","Test","areaIds",List.of(AREA)),201);
        assertThat(foreign.get("id").asString()).isNotEqualTo(provider);
        var edit=Map.of("publicName","Updated","bio","Test","areaIds",List.of(AREA),"expectedVersion",0);
        other.write("PATCH","/providers/me/profile",edit,null,200);
        other.write("PATCH","/providers/me/profile",edit,null,409);
        assertThat(ops.get("/admin/providers?limit=1",200).get("nextCursor").isString()).isTrue();
        other.post(apps,Map.of("documents",List.of(doc)),404);
        assertThat(b.get(apps,200).get("items").size()).isZero();
        var expiredDoc=Map.of("assetId",asset,"documentType","SYNTHETIC_ID","expiresOn","2000-01-01");
        var first=b.post(apps,Map.of("documents",List.of(expiredDoc)),201);
        String firstPath=apps+"/"+first.get("id").asString();
        b.post(firstPath+"/submit",Map.of("expectedVersion",0),409);
        b.post(apps,Map.of("documents",List.of(doc)),409);
        for (String decision:List.of("reject","approve")) {
            var draft=decision.equals("reject")
                    ? b.write("PATCH",firstPath,Map.of("documents",List.of(doc),"expectedVersion",0),null,200)
                    : b.post(apps,Map.of("documents",List.of(doc)),201);
            String id=draft.get("id").asString();
            verifier.get("/admin/verifications/"+id,404);
            other.post(apps+"/"+id+"/submit",Map.of("expectedVersion",0),404);
            b.write("DELETE","/assets/"+asset,null,null,409);
            String submit=apps+"/"+id+"/submit";
            var key=UUID.randomUUID();
            var expected=Map.of("expectedVersion",draft.get("version").asLong());
            var sent=b.write("POST",submit,expected,key,200);
            assertThat(sent).isEqualTo(b.write("POST",submit,expected,key,200));
            assertThat(b.get("/providers/me/profile",200).get("verified").asBoolean()).isFalse();
            assertThat(verifier.get("/admin/verifications?status=SUBMITTED",200).get("items").size()).isEqualTo(1);
            ops.get("/assets/"+asset,404);
            var bytes=verifier.raw("GET","/assets/"+asset,null,new byte[0],null,null,null);
            verifier.expectStatus(bytes,200);
            assertThat(bytes.body()).isEqualTo(sample());
            String review="/admin/verifications/"+id;
            var app=verifier.get(review,200);
            var choices=List.of(Map.of("documentId",app.get("documents").get(0).get("id").asString(),
                    "decision",decision.equals("approve")?"ACCEPTED":"REJECTED"));
            verifier.post(review+"/"+decision,Map.of("reason"," ","expectedVersion",app.get("version").asLong(),"documentDecisions",choices),400);
            verifier.post(review+"/"+decision,Map.of("reason","Sample review","expectedVersion",app.get("version").asLong(),"documentDecisions",choices),200);
            verifier.get("/assets/"+asset,404);
        }
        assertThat(owner().queryForObject("SELECT count(*) FROM operations.audit_log WHERE action='ASSET_READ'",Integer.class)).isEqualTo(2);
        assertThat(b.get("/providers/me/profile",200).get("verified").asBoolean()).isTrue();
        String op="/admin/providers/"+provider;
        ops.post(op+"/suspend",Map.of("reason","Sample hold","expectedVersion",5),200);
        ops.post(op+"/reinstate",Map.of("reason","Reviewed","expectedVersion",6),200);
        // Losing an enrolled factor immediately denies even an already elevated session.
        owner().update("DELETE FROM identity.admin_factors WHERE user_id=(SELECT id FROM identity.users WHERE email_normalized=?)",verifier.email);
        verifier.get("/admin/verifications",503);
        assertThatThrownBy(() -> db.update("UPDATE providers.applications SET reason='changed' WHERE status='REJECTED'"))
                .isInstanceOf(org.springframework.dao.DataAccessException.class);
        assertThat(owner().queryForObject("SELECT count(*) FROM messaging.outbox WHERE event_type='ProviderDecisionRecorded'",Integer.class)).isEqualTo(2);
    }

    @Test
    void runtimeCannotGrantStaffOrMutateAuditAndDecisions() {
        assertThat(db.queryForObject("""
                SELECT has_table_privilege('operations.audit_log','UPDATE')
                    OR has_table_privilege('operations.audit_log','SELECT')
                    OR has_table_privilege('operations.audit_search','UPDATE')
                    OR has_table_privilege('operations.audit_log','DELETE')
                    OR has_table_privilege('identity.admin_factors','INSERT')
                    OR has_column_privilege('identity.admin_factors','ciphertext','UPDATE')
                """,Boolean.class)).isFalse();
        var user=UUID.randomUUID();
        owner().update("""
                INSERT INTO identity.users(id,email_normalized,password_hash,display_name,status,terms_version,privacy_notice_version)
                VALUES(?,?,?,'Synthetic','UNVERIFIED','local-v1','local-v1')
                """,user,user+"@example.test",passwords.encode(Secrets.token()));
        assertThatThrownBy(() -> db.update("INSERT INTO identity.user_roles(user_id,role) VALUES(?,'ADMIN_OPS')",user))
                .isInstanceOf(org.springframework.dao.DataAccessException.class);
    }

    @Test @Order(6)
    void mailRetriesPrivatelyThenClearsDeliveryCopy(@TempDir Path dir) throws Exception {
        Browser b=new Browser();
        String raw=b.register();
        UUID tokenId=db.queryForObject("SELECT id FROM identity.one_time_tokens WHERE token_hash=?",
                UUID.class, Secrets.hash(raw));
        String where=" FROM messaging.outbox WHERE aggregate_id=?";
        var mailbox=dir.resolve("mail");
        var config=new MockEnvironment().withProperty("app.public-base-url","http://localhost")
                .withProperty("APP_LOCAL_MAIL_DIR",mailbox.toString()).withProperty("app.env","prod");
        DeliveryFixture.identity(tokens,db,tx,config).deliver();
        assertThat(Files.exists(mailbox)).isFalse();
        assertThat(db.queryForObject("SELECT attempts"+where,Integer.class,tokenId)).isZero();
        var worker=DeliveryFixture.identity(tokens,db,tx,config.withProperty("app.env","local"));
        Files.createFile(mailbox); // Simulate a broken mailbox on the first attempt.
        String due="UPDATE messaging.outbox SET next_attempt_at=TIMESTAMPTZ '1970-01-01 00:00:00+00' WHERE aggregate_id=?";
        db.update(due,tokenId);
        worker.deliver();
        assertThat(db.queryForObject("SELECT last_error_code"+where,String.class,tokenId)).isEqualTo("DELIVERY_FAILED");
        assertThat(tokens.read(tokenId)).isPresent();
        Files.delete(mailbox);
        db.update(due,tokenId);
        worker.deliver();
        assertThat(db.queryForObject("SELECT status"+where,String.class,tokenId)).isEqualTo("SENT");
        assertThat(tokens.read(tokenId)).isEmpty();
        assertThat(Files.readString(mailbox.resolve(tokenId+".eml")).contains("#token="+raw)).isTrue();
        b.post("/auth/verify-email",Map.of("token",raw),204);
    }

    @Test @Order(4)
    void catalogPublicationSearchAndRevocation() throws Exception {
        var visitor=new Browser();
        assertThat(visitor.get("/categories",200).get("items").size()).isZero();
        assertThat(visitor.get("/offerings",200).get("items").size()).isZero();
        visitor.get("/admin/categories",401);

        var provider=new Browser().active();
        var profile=provider.post("/providers/me/profile",
                Map.of("publicName","Synthetic Catalog Provider","bio","Local catalog test","areaIds",List.of(AREA)),201);
        String providerId=profile.get("id").asString();
        String publicProvider="/providers/"+providerId;
        visitor.get(publicProvider,404);
        provider.get("/admin/categories",403);
        var ops=admin("ADMIN_OPS");
        var verifier=admin("ADMIN_VERIFIER");
        verifier.get("/admin/categories",403);
        var category=ops.post("/admin/categories",Map.of("slug","synthetic-cleaning","label","Synthetic Cleaning","active",true),201);
        String categoryId=category.get("id").asString();
        String adminCategory="/admin/categories/"+categoryId;
        ops.post("/admin/categories",Map.of("slug","synthetic-cleaning","label","Duplicate","active",true),409);
        var ruleCategory=ops.post("/admin/categories",Map.of("slug","synthetic-restricted","label","Synthetic Restricted",
                "credentialRule","Requires a separate trade check","active",true),201);
        assertThat(ops.get("/admin/categories?limit=1",200).get("nextCursor").isString()).isTrue();

        String own="/providers/me/offerings";
        var fixed=new HashMap<String,Object>(Map.of("categoryId",categoryId,"title","Synthetic sweep",
                "description","A test floor service","priceMode","FIXED","fixedPriceCentavos",125000,"durationMinutes",45));
        String application=submitCatalogApplication(provider);
        provider.post(own,fixed,403);
        visitor.get(publicProvider,404);
        var doc=verifier.get("/admin/verifications/"+application,200).get("documents").get(0).get("id").asString();
        verifier.post("/admin/verifications/"+application+"/approve",
                Map.of("expectedVersion",1,"reason","Synthetic catalog check",
                        "documentDecisions",List.of(Map.of("documentId",doc,"decision","ACCEPTED"))),200);
        var view=visitor.get(publicProvider,200);
        assertThat(view.get("reviewCount").asInt()).isZero();
        assertThat(view.get("averageRating").isNull()).isTrue();
        assertThat(view.get("offerings").size()).isZero();

        for (var invalid:List.of(Map.of("fixedPriceCentavos",0),Map.of("fixedPriceCentavos",10000001),
                Map.of("fixedPriceCentavos",1250.5),Map.of("durationMinutes",16),Map.of("priceMode","QUOTE"),
                Map.of("priceMode",0),Map.of("status","PUBLISHED"),Map.of("providerId",UUID.randomUUID().toString()))) {
            var bad=new HashMap<>(fixed);
            bad.putAll(invalid);
            provider.post(own,bad,400);
        }
        var missingDuration=new HashMap<>(fixed);
        missingDuration.remove("durationMinutes");
        provider.post(own,missingDuration,400);

        byte[] source=photoWithMetadata();
        var uploaded=provider.upload(source,"image/png","OFFERING",201);
        assertThat(uploaded.get("scanStatus").asString()).isEqualTo("CLEAN");
        String asset=uploaded.get("id").asString();
        fixed.put("imageAssetId",asset);
        fixed.put("imageConsent",true);
        var draft=provider.post(own,fixed,201);
        String id=draft.get("id").asString();
        String publicOffer="/offerings/"+id;
        String ownOffer=own+"/"+id;
        visitor.get(publicOffer,404);
        visitor.get(publicOffer+"/image",404);
        visitor.get("/assets/"+asset,401);
        provider.write("DELETE","/assets/"+asset,null,null,409);
        var unconsented=new HashMap<>(fixed);
        unconsented.put("imageConsent",false);
        provider.write("PATCH",ownOffer,withVersion(unconsented,0),null,200);
        provider.post(ownOffer+"/publish",Map.of("expectedVersion",0),409);
        provider.post(ownOffer+"/publish",Map.of("expectedVersion",1),200);
        visitor.get(publicOffer+"/image",404);
        provider.write("PATCH",ownOffer,withVersion(fixed,2),null,200);
        var available=visitor.get(publicOffer,200);
        assertThat(available.get("fixedPriceCentavos").asLong()).isEqualTo(125000);
        assertThat(available.get("durationMinutes").asInt()).isEqualTo(45);
        assertThat(available.get("imageUrl").asString()).isEqualTo("/api/v1"+publicOffer+"/image");
        assertThat(available.toString()).doesNotContain(asset,"expectedVersion","imageConsent","status",provider.email);
        var media=visitor.raw("GET",publicOffer+"/image",null,new byte[0],null,null,null);
        visitor.expectStatus(media,200);
        assertThat(media.headers().firstValue("Content-Type")).contains("image/jpeg");
        var derivative=ImageIO.read(new ByteArrayInputStream(media.body()));
        assertThat(derivative.getWidth()).isEqualTo(1200);
        assertThat(derivative.getHeight()).isEqualTo(120);
        assertThat(new String(media.body(),US_ASCII)).doesNotContain("synthetic-location-marker");
        assertThat(provider.raw("GET","/assets/"+asset,null,new byte[0],null,null,null).body()).isEqualTo(source);

        var photo=provider.upload(sample(),"image/png","PROFILE",201).get("id").asString();
        var owner=provider.get("/providers/me/profile",200);
        var profileEdit=Map.of("publicName","Synthetic Catalog Provider","bio","Local catalog test","areaIds",List.of(AREA),
                "profileAssetId",photo,"profileImageConsent",true,"expectedVersion",owner.get("version").asLong());
        owner=provider.write("PATCH","/providers/me/profile",profileEdit,null,200);
        visitor.expectStatus(visitor.raw("GET",publicProvider+"/image",null,new byte[0],null,null,null),200);

        var quote=new HashMap<String,Object>(Map.of("categoryId",categoryId,"title","Synthetic windows",
                "description","A test quote service","priceMode","QUOTE"));
        var quoteDraft=provider.post(own,quote,201);
        String quoteId=quoteDraft.get("id").asString();
        provider.post(own+"/"+quoteId+"/publish",Map.of("expectedVersion",0),200);
        assertThat(visitor.get("/offerings/"+quoteId,200).get("fixedPriceCentavos").isNull()).isTrue();
        var disposable=provider.post(own,quote,201).get("id").asString();
        provider.write("DELETE",own+"/"+disposable+"?expectedVersion=0",null,null,204);
        provider.post(own+"/"+disposable+"/publish",Map.of("expectedVersion",0),404);
        provider.write("DELETE",ownOffer+"?expectedVersion=3",null,null,409);

        var restricted=new HashMap<>(quote);
        restricted.put("categoryId",ruleCategory.get("id").asString());
        String restrictedId=provider.post(own,restricted,201).get("id").asString();
        provider.post(own+"/"+restrictedId+"/publish",Map.of("expectedVersion",0),409);
        var other=new Browser().active();
        other.post("/providers/me/profile",Map.of("publicName","Other Provider","bio","Test","areaIds",List.of(AREA)),201);
        other.write("DELETE",ownOffer+"?expectedVersion=3",null,null,404);
        other.post(ownOffer+"/unpublish",Map.of("expectedVersion",3),404);
        other.get("/assets/"+asset,404);
        assertThat(other.get(own,200).get("items").size()).isZero();

        owner().update("UPDATE catalog.offerings SET created_at='2026-01-01T00:00:00Z' WHERE id IN (?,?)",
                UUID.fromString(id),UUID.fromString(quoteId));
        String filtered="/offerings?areaId="+AREA+"&categoryId="+categoryId+"&providerId="+providerId;
        var first=visitor.get(filtered+"&limit=1",200);
        var second=visitor.get(filtered+"&limit=1&cursor="+first.get("nextCursor").asString(),200);
        assertThat(List.of(first.get("items").get(0).get("id").asString(),second.get("items").get(0).get("id").asString()))
                .containsExactlyInAnyOrder(id,quoteId);
        assertThat(second.get("nextCursor").isNull()).isTrue();
        assertThat(visitor.get(filtered+"&priceMode=FIXED&q=SWEEP",200).get("items").get(0).get("id").asString()).isEqualTo(id);
        assertThat(visitor.get(filtered+"&priceMode=QUOTE",200).get("items").get(0).get("id").asString()).isEqualTo(quoteId);
        assertThat(visitor.get(filtered+"&q=untested",200).get("items").size()).isZero();
        assertThat(visitor.get(filtered+"&cursor=bad",400).get("code").asString()).isEqualTo("INVALID_CURSOR");
        visitor.get("/offerings?latitude=0",400);
        visitor.get("/offerings?areaId="+UUID.randomUUID(),400);
        visitor.get("/offerings?limit=51",400);

        var inactive=Map.of("label","Synthetic Cleaning","active",false,"expectedVersion",0);
        ops.write("PATCH",adminCategory,inactive,null,200);
        ops.write("PATCH",adminCategory,inactive,null,409);
        assertThat(visitor.get(filtered,200).get("items").size()).isZero();
        visitor.get(publicOffer,404);
        visitor.get(publicOffer+"/image",404);
        ops.write("PATCH",adminCategory,Map.of("label","Synthetic Cleaning","active",true,"expectedVersion",1),null,200);
        var profileVersion=owner.get("version").asLong();
        String suspension="/admin/providers/"+providerId;
        ops.post(suspension+"/suspend",Map.of("reason","Synthetic visibility check","expectedVersion",profileVersion),200);
        visitor.get(publicProvider,404);
        visitor.get(publicProvider+"/image",404);
        visitor.get(publicOffer,404);
        assertThat(visitor.get(filtered,200).get("items").size()).isZero();
        ops.post(suspension+"/reinstate",Map.of("reason","Synthetic reinstatement","expectedVersion",profileVersion+1),200);
        owner().update("UPDATE providers.areas SET active=false WHERE id=?",UUID.fromString(AREA));
        try {
            visitor.get(publicProvider,404);
            visitor.get(publicOffer,404);
            assertThat(visitor.get("/areas",200).get("items").size()).isZero();
        } finally {
            owner().update("UPDATE providers.areas SET active=true WHERE id=?",UUID.fromString(AREA));
        }
        provider.post(ownOffer+"/unpublish",Map.of("expectedVersion",3),200);
        provider.write("DELETE",ownOffer+"?expectedVersion=4",null,null,409);
        visitor.get(publicOffer,404);
        var revoke=new HashMap<String,Object>(profileEdit);
        revoke.put("profileImageConsent",false);
        revoke.put("expectedVersion",profileVersion+2);
        provider.write("PATCH","/providers/me/profile",revoke,null,200);
        visitor.get(publicProvider+"/image",404);
        owner().update("UPDATE identity.users SET status='DISABLED' WHERE email_normalized=?",provider.email);
        visitor.get(publicProvider,404);
        visitor.get("/offerings/"+quoteId,404);
    }

    String submitCatalogApplication(Browser provider) throws Exception {
        String asset=provider.upload(sample(),"image/png","VERIFICATION",201).get("id").asString();
        var doc=Map.of("assetId",asset,"documentType","SYNTHETIC_ID","expiresOn",LocalDate.now().plusYears(1).toString());
        String id=provider.post("/providers/me/applications",Map.of("documents",List.of(doc)),201).get("id").asString();
        provider.post("/providers/me/applications/"+id+"/submit",Map.of("expectedVersion",0),200);
        return id;
    }

    private static Map<String,Object> withVersion(Map<String,Object> fields, long version) {
        var input=new HashMap<>(fields);
        input.put("expectedVersion",version);
        return input;
    }

    private static byte[] photoWithMetadata() throws Exception {
        var image=new BufferedImage(1600,160,BufferedImage.TYPE_INT_RGB);
        var writer=ImageIO.getImageWritersByFormatName("png").next();
        var bytes=new ByteArrayOutputStream();
        try (var output=new javax.imageio.stream.MemoryCacheImageOutputStream(bytes)) {
            writer.setOutput(output);
            var metadata=writer.getDefaultImageMetadata(javax.imageio.ImageTypeSpecifier.createFromRenderedImage(image),null);
            var root=new javax.imageio.metadata.IIOMetadataNode("javax_imageio_png_1.0");
            var text=new javax.imageio.metadata.IIOMetadataNode("tEXt");
            var entry=new javax.imageio.metadata.IIOMetadataNode("tEXtEntry");
            entry.setAttribute("keyword","Location");
            entry.setAttribute("value","synthetic-location-marker");
            text.appendChild(entry);
            root.appendChild(text);
            metadata.mergeTree(root.getNodeName(),root);
            writer.write(null,new javax.imageio.IIOImage(image,null,metadata),null);
        } finally { writer.dispose(); }
        return bytes.toByteArray();
    }

    @Test @Order(5)
    void directCalendarRace() throws Exception { new BookingChecks(this).direct(); }

    @Test @Order(5)
    void competingQuotes() throws Exception { new BookingChecks(this).quotes(); }

    @Test @Order(5)
    void competingCustomers() throws Exception { new BookingChecks(this).competingCustomers(); }

    @Test @Order(5)
    void bookingClockBoundaries() throws Exception { new BookingChecks(this).timeBoundaries(); }

    @Test @Order(5)
    void bookingCompletionLifecycle() throws Exception { new BookingChecks(this).completionLifecycle(); }

    @Test @Order(5)
    void deadlinesWithoutWorker() throws Exception { new BookingChecks(this).expiry(); }

    @Test @Order(5)
    void participantCommunication() throws Exception { new BookingChecks(this).communication(); }

    @Test @Order(5)
    void notificationLeaseRecovery(@TempDir Path directory) throws Exception { new BookingChecks(this).delivery(directory); }

    @Test @Order(5)
    void cashEventsAndSafeReads() throws Exception { new BookingChecks(this).cashEvents(); }

    @Test @Order(5)
    void cashCommandGuards() throws Exception { new BookingChecks(this).cashCommands(); }

    @Test @Order(5)
    void cashAndBookingDisputes() throws Exception { new BookingChecks(this).disputes(); }

        @Test @Order(5)
        @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named="booking.browser.port",matches="[1-9][0-9]{0,4}")
        void bookingBrowser() throws Exception { new BookingChecks(this).browser(PASSWORD); }

    @Test @Order(5)
    @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named="candidate.load",matches="true")
    void candidateLoad() throws Exception { CandidateLoad.run(this); }

    @Test @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named="catalog.preview",matches="verify|serve")
    void sampleCatalog() throws Exception {
        CatalogPreview.populate(this);
        if ("serve".equals(System.getProperty("catalog.preview"))) CatalogPreview.serve(this);
    }

    @Test @Order(6)
    void missingScannerNeverPromotesContent() throws Exception {
        scanner.stop();
        var user=new Browser().active();
        var file=user.upload(sample(),"image/png","VERIFICATION",201);
        assertThat(file.get("scanStatus").asString()).isEqualTo("PENDING");
        user.get("/assets/"+file.get("id").asString(),404);
    }
}
