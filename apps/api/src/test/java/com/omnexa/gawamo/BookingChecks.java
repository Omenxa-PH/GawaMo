package com.omnexa.gawamo;

import java.net.http.HttpResponse;
import java.sql.SQLException;
import java.time.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.web.bind.annotation.RequestMethod;
import tools.jackson.databind.JsonNode;
import com.omnexa.gawamo.IdentityIT.Browser;
import com.omnexa.gawamo.messaging.internal.CashEventWorker;
import com.omnexa.gawamo.messaging.internal.DeliveryFixture;
import com.omnexa.gawamo.payments.api.CashReconciliation;
import com.omnexa.gawamo.payments.internal.CashCommandFixture;
import com.omnexa.gawamo.shared.Publication;
import static com.omnexa.gawamo.IdentityIT.AREA;
import static org.assertj.core.api.Assertions.*;

/** Real HTTP sessions using the same PostgreSQL, object store, MFA and scanner as IdentityIT. */
final class BookingChecks {
    private static final String SCHEDULE="/providers/me/schedule", JOBS="/job-requests", BOOKINGS="/bookings";
    private static final Map<String,Integer> V0=Map.of("expectedVersion",0), V1=Map.of("expectedVersion",1);
    private static final Map<String,Integer> ACCEPT=Map.of("expectedVersion",0,"requestVersion",0);
    private static final Map<String,Object> REASON=Map.of("expectedVersion",0,"reason","Plans changed");
    private static final String PRIVATE="Private street marker", NOTE="Private entry marker";
    private final IdentityIT api;
    private final JdbcTemplate db;
    private final Browser customer,verifier,ops;
    private final String category,address;
    private final LocalDate day=LocalDate.now(ZoneId.of("Asia/Manila")).plusDays(3);
    private final String start=day+"T01:00:00Z",end=day+"T02:00:00Z";

    BookingChecks(IdentityIT api) throws Exception {
        this.api=api;
        db=api.db;
        customer=api.new Browser().active();
        address=address(customer);
        ops=api.admin("ADMIN_OPS");
        verifier=api.admin("ADMIN_VERIFIER");
        category=id(ops.post("/admin/categories",Map.of("slug","jobs-"+UUID.randomUUID(),"label","Test service","active",true),201));
    }

    private static String id(JsonNode node) { return node.get("id").asString(); }
    static String address(Browser b) throws Exception {
        return id(b.post("/me/addresses",Map.of("label","Home","line1",PRIVATE,"areaId",AREA),201));
    }

    Browser provider() throws Exception {
        var p=api.new Browser().active();
        p.post("/providers/me/profile",Map.of("publicName","Local provider","bio","Test","areaIds",List.of(AREA)),201);
        String app="/admin/verifications/"+api.submitCatalogApplication(p);
        var doc=verifier.get(app,200).get("documents").get(0);
        verifier.post(app+"/approve",Map.of("expectedVersion",1,"reason","Synthetic approval",
                "documentDecisions",List.of(Map.of("documentId",id(doc),"decision","ACCEPTED"))),200);
        assertThat(p.get(SCHEDULE,200).get("version").asInt()).isZero();
        p.write("PUT",SCHEDULE,schedule(),null,200);
        return p;
    }

    private Map<String,Object> schedule() {
        var week=List.of(Map.of("dayOfWeek",day.getDayOfWeek().getValue(),"startLocal","07:00","endLocal","12:00"),
                Map.of("dayOfWeek",day.plusDays(1).getDayOfWeek().getValue(),"startLocal","08:00","endLocal","15:00"));
        var dates=List.of(Map.of("localDate",day.toString(),"closed",false,"intervals",
                        List.of(Map.of("startLocal","09:00","endLocal","12:00"))),
                Map.of("localDate",day.plusDays(1).toString(),"closed",true,"intervals",List.of()));
        return Map.of("expectedVersion",0,"weekly",week,"overrides",dates);
    }

    private Map<String,Object> fields(boolean fixed) {
        var fields=new HashMap<String,Object>(Map.of("categoryId",category,"title","Original title",
                "description","Original scope","priceMode",fixed?"FIXED":"QUOTE"));
        if (fixed) { fields.put("fixedPriceCentavos",12345); fields.put("durationMinutes",60); }
        return fields;
    }

    String offer(Browser p,boolean fixed) throws Exception {
        String path="/providers/me/offerings";
        String id=id(p.post(path,fields(fixed),201));
        p.post(path+"/"+id+"/publish",V0,200);
        return id;
    }

    private Browser anotherSession(Browser b) throws Exception {
        Browser other=api.new Browser();
        other.email=b.email;
        other.login();
        return other;
    }

    private HttpResponse<byte[]> compete(Browser client,String path,UUID key,Map<String,Integer> data,
                                         CyclicBarrier barrier) throws Exception {
        client.bootstrap();
        barrier.await(10,TimeUnit.SECONDS);
        return client.raw("POST",path+"/accept","application/json",api.json.writeValueAsBytes(data),
                IdentityIT.ORIGIN,client.csrf,key);
    }

    private record Winner(int index,JsonNode result) {}
    private Winner race(Browser first,Browser second,String a,String b,Map<String,Integer> data,String conflict) throws Exception {
        var barrier=new CyclicBarrier(2);
        var keys=List.of(UUID.randomUUID(),UUID.randomUUID());
        try (var pool=Executors.newVirtualThreadPerTaskExecutor()) {
            var left=pool.submit(() -> compete(first,a,keys.getFirst(),data,barrier));
            var right=pool.submit(() -> compete(second,b,keys.getLast(),data,barrier));
            var results=List.of(left.get(),right.get());
            assertThat(results.stream().map(HttpResponse::statusCode)).containsExactlyInAnyOrder(200,409);
            int i=results.getFirst().statusCode()==200?0:1;
            assertThat(first.expect(results.get(1-i),409).path("code").asString()).isEqualTo(conflict);
            var result=first.expect(results.get(i),200);
            var replay=(i==0?first:second).write("POST",(i==0?a:b)+"/accept",data,keys.get(i),200);
            assertThat(id(replay)).isEqualTo(id(result));
            assertThat(result.get("status").asString()).isEqualTo("CONFIRMED");
            return new Winner(i,result);
        }
    }

    Map<String,Object> direct(String offer,String location,String at) {
        return new HashMap<>(Map.of("offeringId",offer,"addressId",location,"startAt",at,"notes",NOTE,"offerVersion",1));
    }

    CandidateLoad.User loadUser(Browser buyer,String location,String offering) throws Exception {
        buyer.bootstrap();
        return new CandidateLoad.User(buyer,offering,day,api.json.writeValueAsBytes(direct(offering,location,start)));
    }

    CandidateLoad.User firstLoadUser(String offering) throws Exception { return loadUser(customer,address,offering); }

    void cashEvents() throws Exception {
        var provider=provider();
        var outsider=api.new Browser().active();
        String offering=offer(provider,true);
        String booking=id(customer.post(BOOKINGS,direct(offering,address,start),201));
        String path=BOOKINGS+"/"+booking;
        String cash=path+"/cash";
        customer.get(cash,404);
        provider.post(path+"/accept",V0,200);
        UUID confirmation=event(booking,"BookingConfirmed");
        db.update("UPDATE messaging.outbox SET status='SENT' WHERE event_id=?",confirmation);
        api.new Browser().get(cash,401);
        outsider.get(cash,404);
        assertThat(customer.get(cash,503).path("code").asString()).isEqualTo("CASH_RECORD_PENDING");
        provider.get(cash,503);
        assertThat(db.queryForObject("SELECT count(*) FROM payments.cash_records WHERE booking_id=?::uuid",Integer.class,booking)).isZero();
        api.tx.executeWithoutResult(ignored -> api.context.getBean(Publication.class).append("BookingConfirmed",UUID.fromString(booking)));
        var worker=api.context.getBean(CashEventWorker.class);
        try (var pool=Executors.newVirtualThreadPerTaskExecutor()) {
            var first=pool.submit(worker::deliver);
            var second=pool.submit(worker::deliver);
            first.get(10,TimeUnit.SECONDS);
            second.get(10,TimeUnit.SECONDS);
        }
        drainCash(worker);
        var due=customer.get(cash,200);
        assertThat(provider.get(cash,200)).isEqualTo(due);
        assertThat(due.path("status").asString()).isEqualTo("CASH_DUE");
        assertThat(due.path("expectedCentavos").asLong()).isEqualTo(12345);
        assertThat(due.path("currency").asString()).isEqualTo("PHP");
        assertThat(due.path("version").asLong()).isZero();
        assertThat(eventStatus(confirmation)).isEqualTo("SENT");
        assertThat(db.queryForObject("SELECT count(*) FROM messaging.outbox WHERE aggregate_id=?::uuid AND cash_applied_at IS NOT NULL",
                Integer.class,booking)).isEqualTo(2);

        customer.post(path+"/cancel",Map.of("expectedVersion",1,"reason","Synthetic cancellation"),200);
        customer.get(cash,503);
        drainCash(worker);
        assertThat(customer.get(cash,200).path("status").asString()).isEqualTo("CASH_VOID");
        assertThat(db.queryForList("SELECT status FROM payments.cash_history WHERE booking_id=?::uuid ORDER BY version",String.class,booking))
                .containsExactly("CASH_DUE","CASH_VOID");

        String later=id(customer.post(BOOKINGS,direct(offering,address,start),201));
        String laterPath=BOOKINGS+"/"+later;
        provider.post(laterPath+"/accept",V0,200);
        UUID delayed=event(later,"BookingConfirmed");
        db.update("UPDATE messaging.outbox SET cash_retry_at=now()+interval '1 day' WHERE event_id=?",delayed);
        customer.post(laterPath+"/cancel",Map.of("expectedVersion",1,"reason","Cancel before replay"),200);
        drainCash(worker);
        var alreadyVoid=customer.get(laterPath+"/cash",200);
        assertThat(alreadyVoid.path("status").asString()).isEqualTo("CASH_VOID");
        db.update("UPDATE messaging.outbox SET cash_retry_at=null WHERE event_id=?",delayed);
        drainCash(worker);
        assertThat(customer.get(laterPath+"/cash",200)).isEqualTo(alreadyVoid);
        assertThat(db.queryForList("SELECT status FROM payments.cash_history WHERE booking_id=?::uuid",String.class,later))
                .containsExactly("CASH_VOID");

        String neverConfirmed=id(customer.post(BOOKINGS,direct(offering,address,start),201));
        customer.post(BOOKINGS+"/"+neverConfirmed+"/cancel",REASON,200);
        drainCash(worker);
        customer.get(BOOKINGS+"/"+neverConfirmed+"/cash",404);
        var routes=api.context.getBean("requestMappingHandlerMapping",org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping.class);
        assertThat(routes.getHandlerMethods().keySet().stream()
                .filter(route -> route.getPatternValues().stream().anyMatch(pattern -> pattern.contains("/cash"))))
                .extracting(route -> tuple(route.getPatternValues(),route.getMethodsCondition().getMethods()))
                .containsExactlyInAnyOrder(
                        tuple(Set.of("/api/v1/bookings/{id}/cash"),Set.of(RequestMethod.GET)),
                        tuple(Set.of("/api/v1/bookings/{id}/cash/report"),Set.of(RequestMethod.POST)),
                        tuple(Set.of("/api/v1/bookings/{id}/cash/confirm"),Set.of(RequestMethod.POST)),
                        tuple(Set.of("/api/v1/bookings/{id}/cash/dispute"),Set.of(RequestMethod.POST)));
    }

    private void drainCash(CashEventWorker worker) {
        for (int batch=0;batch<32;batch++) {
            if (db.queryForObject("""
                    SELECT count(*) FROM messaging.outbox WHERE cash_applied_at IS NULL
                    AND event_type IN ('BookingConfirmed','BookingCancelled')
                    AND coalesce(cash_retry_at,created_at)<=statement_timestamp()
                    """,Integer.class)==0) return;
            worker.deliver();
        }
        throw new AssertionError("Cash event queue did not drain");
    }

    void cashCommands() throws Exception {
        var provider=provider();
        var outsider=api.new Browser().active();
        String booking=id(customer.post(BOOKINGS,direct(offer(provider,true),address,start),201));
        provider.post(BOOKINGS+"/"+booking+"/accept",V0,200);
        CashCommandFixture.verify(api.context,UUID.fromString(booking),UUID.fromString(id(customer.get("/me",200))),
            UUID.fromString(id(provider.get("/me",200))),UUID.fromString(id(outsider.get("/me",200))));
    }

    void privacyHold() throws Exception {
        var provider=provider();
        String path=BOOKINGS+"/"+id(customer.post(BOOKINGS,direct(offer(provider,true),address,start),201));
        provider.post(path+"/accept",V0,200);
        customer.post(path+"/disputes",Map.of("reason","Scheduling","details","Synthetic hold"),201);
        var privacy=api.admin("ADMIN_PRIVACY");
        for (var participant:List.of(customer,provider)) {
            String request="/admin/privacy-requests/"+id(participant.post("/me/privacy-requests",Map.of("kind","DEACTIVATION"),201));
            privacy.post(request+"/claim",V0,200);
            privacy.post(request+"/resolve",Map.of("expectedVersion",1,"outcome","DEACTIVATED","reason","Review"),409);
            assertThat(privacy.get(request,200).at("/request/status").asString()).isEqualTo("IN_REVIEW");
            assertThat(participant.get(path,200).get("holdFlag").asBoolean()).isTrue();
        }
    }

    void disputes() throws Exception {
        var provider=provider();
        String offering=offer(provider,true);
        var booked=customer.post(BOOKINGS,direct(offering,address,start),201);
        UUID booking=UUID.fromString(id(booked));
        String path=BOOKINGS+"/"+booking;
        String cash=path+"/cash";
        String cases=path+"/disputes";
        provider.post(path+"/accept",V0,200);
        String secondStart=day+"T02:00:00Z";
        String otherPath=BOOKINGS+"/"+id(customer.post(BOOKINGS,direct(offering,address,secondStart),201));
        provider.post(otherPath+"/accept",V0,200);
        api.context.getBean(CashReconciliation.class).reconcile(booking);
        api.time().at(Instant.parse(start));
        provider=anotherSession(provider);
        var buyer=anotherSession(customer);
        var other=api.new Browser().active();
        var support=api.admin("ADMIN_SUPPORT");
        long price=booked.get("priceCentavos").asLong();
        String reviews=path+"/reviews";
        var review=Map.of("rating",4,"comment","The windows were cleaned as agreed.");
        buyer.post(reviews,review,409);
        provider.post(path+"/start",V1,200);
        provider.post(path+"/request-completion",Map.of("expectedVersion",2,"note","Work finished"),200);
        var mismatch=Map.of("expectedVersion",0,"reportedCentavos",price+1);
        assertThat(provider.post(cash+"/report",mismatch,409).get("code").asString()).isEqualTo("CASH_AMOUNT_MISMATCH");
        var input=Map.of("reason","Cash amount disagreement","details","The reported amount did not match the booking");
        var cashInput=new HashMap<String,Object>(input);
        cashInput.put("expectedVersion",0);
        buyer.post(cash+"/dispute",cashInput,409);
        other.post(cases,input,404);
        other.get(cases,404);
        var key=UUID.randomUUID();
        String first=id(buyer.write("POST",cases,input,key,201));
        assertThat(id(buyer.write("POST",cases,input,key,201))).isEqualTo(first);
        provider.post(cases,input,409);
        assertThat(provider.get(cases,200).at("/items/0/id").asString()).isEqualTo(first);
        assertThat(buyer.get(cash,200).get("status").asString()).isEqualTo("CASH_DUE");
        assertThat(buyer.get(path,200).get("holdFlag").asBoolean()).isTrue();
        buyer.post(path+"/confirm-completion",Map.of("expectedVersion",4),409);
        provider.post(cash+"/report",Map.of("expectedVersion",0,"reportedCentavos",price),409);
        buyer.get("/admin/disputes/"+first,403);
        assertThat(support.get("/admin/disputes?status=OPEN",200).toString()).contains(first);
        resolveDispute(support,first);
        assertThat(buyer.get(path,200).get("holdFlag").asBoolean()).isFalse();
        assertThat(buyer.get(cash,200).get("version").asLong()).isZero();

        provider.post(cash+"/report",Map.of("expectedVersion",0,"reportedCentavos",price),200);
        buyer.post(path+"/confirm-completion",Map.of("expectedVersion",5),200);
        buyer.post(cash+"/confirm",V1,200);
        provider.post(cash+"/dispute",cashInput,409);
        cashInput.put("expectedVersion",2);
        other.post(cash+"/dispute",cashInput,404);
        String second=id(provider.post(cash+"/dispute",cashInput,201));
        assertThat(buyer.get(path,200).get("holdFlag").asBoolean()).isTrue();
        assertThat(buyer.get(cash,200).get("status").asString()).isEqualTo("CASH_DISPUTED");
        buyer.post(reviews,review,409);
        resolveDispute(support,second);
        var completed=buyer.get(path,200);
        assertThat(completed.get("holdFlag").asBoolean()).isFalse();
        assertThat(completed.get("status").asString()).isEqualTo("COMPLETED");
        assertThat(completed.get("allowedActions").toString()).contains("REVIEW");
        assertThat(provider.get(path,200).get("allowedActions").toString()).doesNotContain("REVIEW");
        var visitor=api.new Browser();
        String publicProvider="/providers/"+booked.get("providerId").asString();
        assertThat(visitor.get(publicProvider,200).get("averageRating").isNull()).isTrue();
        assertThat(visitor.get(publicProvider+"/reviews",200).get("items").isEmpty()).isTrue();
        assertThat(buyer.get(cash,200).get("status").asString()).isEqualTo("CASH_DISPUTED");
        provider.post(reviews,review,403);
        other.post(reviews,review,404);
        buyer.post(reviews,Map.of("rating",6),400);
        buyer.post(reviews,Map.of("rating",4,"comment","x".repeat(1001)),400);
        var reviewKey=UUID.randomUUID();
        var posted=buyer.write("POST",reviews,review,reviewKey,201);
        assertThat(posted.get("reviewerDisplayName").asString()).isEqualTo("Verified customer");
        assertThat(posted.toString()).doesNotContain(id(buyer.get("/me",200)),PRIVATE,NOTE);
        assertThat(buyer.write("POST",reviews,review,reviewKey,201)).isEqualTo(posted);
        buyer.post(reviews,review,409);
        assertThat(buyer.get(path,200).get("allowedActions").toString()).doesNotContain("REVIEW");
        assertThat(visitor.get(publicProvider+"/reviews",200).at("/items/0")).isEqualTo(posted);
        var rated=visitor.get(publicProvider,200);
        assertThat(rated.get("reviewCount").asInt()).isEqualTo(1);
        assertThat(rated.get("averageRating").asDouble()).isEqualTo(4);
        api.time().at(Instant.parse(secondStart));
        provider=anotherSession(provider);
        buyer=anotherSession(buyer);
        provider.post(otherPath+"/start",V1,200);
        provider.post(otherPath+"/request-completion",Map.of("expectedVersion",2,"note","Work finished"),200);
        buyer.post(otherPath+"/confirm-completion",Map.of("expectedVersion",3),200);
        buyer.get(otherPath+"/cash",503);
        var otherReview=buyer.post(otherPath+"/reviews",Map.of("rating",3),201);
        assertThat(visitor.get(publicProvider,200).get("averageRating").asDouble()).isEqualTo(3.5);
        support=api.admin("ADMIN_SUPPORT");
        String moderation="/admin/reviews/"+id(posted);
        var hide=Map.of("expectedVersion",0,"reason","Investigate a reported comment");
        other=anotherSession(other);
        other.get("/admin/reviews",403);
        other.post(moderation+"/hide",hide,403);
        anotherSession(support).get("/admin/reviews",403);
        String hold=id(buyer.post(cases,input,201));
        support.post(moderation+"/hide",hide,409);
        resolveDispute(support,hold);
        assertThat(support.post(moderation+"/hide",hide,200).get("visibility").asString()).isEqualTo("HIDDEN");
        assertThat(support.get("/admin/reviews?visibility=HIDDEN",200).toString()).contains(id(posted),"Investigate a reported comment");
        var visible=visitor.get(publicProvider+"/reviews",200).get("items");
        assertThat(visible.size()).isEqualTo(1);
        assertThat(id(visible.get(0))).isEqualTo(id(otherReview));
        assertThat(visitor.get(publicProvider,200).get("averageRating").asDouble()).isEqualTo(3);
        assertThat(buyer.get(path,200).get("allowedActions").toString()).doesNotContain("REVIEW");
        var restore=Map.of("expectedVersion",1,"reason","Review confirmed after investigation");
        support.post(moderation+"/restore",Map.of("expectedVersion",0,"reason","Stale moderation"),409);
        assertThat(support.post(moderation+"/restore",restore,200).get("comment").asString()).isEqualTo(posted.get("comment").asString());
        assertThat(visitor.get(publicProvider,200).get("averageRating").asDouble()).isEqualTo(3.5);
        assertThat(visitor.get(publicProvider+"/reviews",200).toString()).doesNotContain("moderationReason","Investigate a reported comment",
            "Review confirmed after investigation",PRIVATE);
        assertThat(api.owner().queryForList("SELECT reason FROM operations.audit_log WHERE target_type='REVIEW' AND target_id=?::uuid",
            String.class,id(posted))).containsExactlyInAnyOrder("Investigate a reported comment","Review confirmed after investigation");
        assertThat(api.owner().queryForList("SELECT reason FROM operations.audit_log WHERE action='DISPUTE_RESOLVED' AND target_id=?::uuid",
                String.class,second)).containsExactly("Participants were contacted; no payment correction");
    }

    private void resolveDispute(Browser support,String id) throws Exception {
        String path="/admin/disputes/"+id;
        var detail=support.get(path,200);
        assertThat(detail.at("/booking/holdFlag").asBoolean()).isTrue();
        assertThat(detail.toString()).doesNotContain(PRIVATE);
        assertThat(support.post(path+"/start-review",V0,200).get("status").asString()).isEqualTo("IN_REVIEW");
        var outcome="Participants were contacted; no payment correction";
        support.post(path+"/resolve",Map.of("expectedVersion",0,"resolution",outcome),409);
        var resolution=Map.of("expectedVersion",1,"resolution",outcome);
        var key=UUID.randomUUID();
        assertThat(support.write("POST",path+"/resolve",resolution,key,200).get("status").asString()).isEqualTo("RESOLVED");
        assertThat(support.write("POST",path+"/resolve",resolution,key,200).get("version").asLong()).isEqualTo(2);
    }

        void communication() throws Exception {
        var provider=provider();
        var outsider=api.new Browser().active();
        var support=api.admin("ADMIN_SUPPORT");
        String booking=id(customer.post(BOOKINGS,direct(offer(provider,true),address,start),201));
        var scope=Map.of("bookingId",booking);
        outsider.post("/conversations",scope,404);
        customer.write("POST","/conversations",scope,null,400);
        String thread=id(customer.post("/conversations",scope,201));
        assertThat(id(provider.post("/conversations",scope,201))).isEqualTo(thread);
        assertThat(id(customer.get("/conversations",200).at("/items/0"))).isEqualTo(thread);
        assertThat(id(provider.get("/conversations",200).at("/items/0"))).isEqualTo(thread);
        assertThat(outsider.get("/conversations",200).get("items").size()).isZero();
        String path="/conversations/"+thread;
        outsider.get(path,404);
        outsider.get(path+"/messages",404);
        outsider.post(path+"/read",Map.of("lastReadMessageId",UUID.randomUUID()),404);
        UUID clientMessage=UUID.randomUUID();
        var firstInput=Map.of("body","First coordination note","clientMessageId",clientMessage);
        UUID retry=UUID.randomUUID();
        String first=id(customer.write("POST",path+"/messages",firstInput,retry,201));
        assertThat(id(customer.write("POST",path+"/messages",firstInput,retry,201))).isEqualTo(first);
        assertThat(id(customer.post(path+"/messages",firstInput,201))).isEqualTo(first);
        customer.post(path+"/messages",Map.of("body","Changed note","clientMessageId",clientMessage),409);
        outsider.post(path+"/messages",firstInput,404);
        String second=id(customer.post(path+"/messages",chat("Second coordination note"),201));
        String answer=id(provider.post(path+"/messages",chat("Provider response"),201));
        assertThat(provider.get(path,200).path("unreadCount").asInt()).isEqualTo(2);
        var latest=provider.get(path+"/messages?limit=1",200);
        assertThat(id(latest.at("/items/0"))).isEqualTo(answer);
        assertThat(id(provider.get(path+"/messages?limit=1&cursor="+latest.path("nextCursor").asString(),200).at("/items/0"))).isEqualTo(second);
        var poll=provider.get(path+"/messages?afterId="+first,200);
        assertThat(id(poll.at("/items/0"))).isEqualTo(second);
        assertThat(id(poll.at("/items/1"))).isEqualTo(answer);
        provider.get(path+"/messages?afterId="+UUID.randomUUID(),404);
        provider.get(path+"/messages?afterId="+first+"&cursor="+latest.path("nextCursor").asString(),400);
        provider.post(path+"/read",Map.of("lastReadMessageId",answer),204);
        provider.post(path+"/read",Map.of("lastReadMessageId",first),204);
        assertThat(provider.get(path,200).path("unreadCount").asInt()).isZero();
        assertThat(customer.get(path,200).path("unreadCount").asInt()).isEqualTo(1);

        var report=Map.of("messageId",first,"reason","Synthetic safety concern");
        customer.post(path+"/reports",report,404);
        outsider.post(path+"/reports",report,404);
        String reportId=id(provider.post(path+"/reports",report,201));
        var reports=ops.get("/admin/message-reports",200);
        assertThat(reports.get("items").toString()).contains(reportId).doesNotContain("First coordination note","Synthetic safety concern");
        support.get("/admin/message-reports/"+reportId,404);
        ops.write("PUT","/admin/message-reports/"+reportId+"/assignment",Map.of("assigneeId",id(support.get("/me",200))),null,204);
        ops.get("/admin/message-reports/"+reportId,403);
        assertThat(support.get("/admin/message-reports/"+reportId,200).path("body").asString()).isEqualTo("First coordination note");
        assertThat(api.owner().queryForObject("SELECT count(*) FROM operations.audit_log WHERE target_id=?::uuid AND action LIKE 'MESSAGE_REPORT_%'",
            Integer.class,reportId)).isEqualTo(2);

        String job=id(customer.post(JOBS,Map.of("categoryId",category,"addressId",address,"description","Quote discussion",
            "windowStart",start,"windowEnd",day+"T04:00:00Z"),201));
        String providerId=id(provider.get("/providers/me/profile",200));
        var quoteScope=Map.of("requestId",job,"providerId",providerId);
        customer.post("/conversations",quoteScope,404);
        var quote=provider.post(JOBS+"/"+job+"/quotes",Map.of("offeringId",offer(provider,false),"amountCentavos",20000,
            "scope","Agreed service scope","startAt",start,"endAt",end),201);
        String quoteThread="/conversations/"+id(customer.post("/conversations",quoteScope,201));
        provider.write("PUT",path+"/block",Map.of("blocked",true),null,200);
        customer.post(quoteThread+"/messages",chat("Blocked in a different thread"),409);
        customer.write("PUT",quoteThread+"/block",Map.of("blocked",false),null,200);
        provider.post(path+"/messages",chat("Also blocked on this side"),409);
        assertThat(provider.get(path+"/messages",200).path("items").size()).isEqualTo(3);
        provider.write("PUT",quoteThread+"/block",Map.of("blocked",false),null,200);
        customer.post(quoteThread+"/messages",chat("Question about the quote"),201);
        customer.post(BOOKINGS+"/"+booking+"/cancel",REASON,200);
        var booked=customer.post("/quotes/"+id(quote)+"/accept",ACCEPT,200);
        var newThread=customer.post("/conversations",Map.of("bookingId",id(booked)),201);
        assertThat(newThread.path("previousConversationId").asString()).isEqualTo(quoteThread.substring("/conversations/".length()));
        assertThat(customer.get("/conversations/"+id(newThread)+"/messages",200).path("items").size()).isZero();
        assertThat(provider.get(quoteThread,200).path("readOnly").asBoolean()).isTrue();
        provider.post(quoteThread+"/messages",chat("Closed quote"),409);
        assertThat(customer.get(path,200).path("readOnly").asBoolean()).isTrue();
        customer.post(path+"/messages",chat("Closed booking"),409);
        assertThat(db.queryForList("SELECT payload_json::text FROM messaging.outbox WHERE event_type='MessageSent'",String.class))
            .allSatisfy(payload -> assertThat(payload).startsWith("{\"messageId\":").doesNotContain("coordination","example.test",PRIVATE));
        }

        private static Map<String,Object> chat(String text) { return Map.of("body",text,"clientMessageId",UUID.randomUUID()); }

        void delivery(Path directory) throws Exception {
        var provider=provider();
        var stranger=api.new Browser().active();
        UUID customerId=UUID.fromString(id(customer.get("/me",200)));
        String booking=id(customer.post(BOOKINGS,direct(offer(provider,true),address,start),201));
        provider.post(BOOKINGS+"/"+booking+"/accept",V0,200);
        UUID confirmed=event(booking,"BookingConfirmed");
        db.update("UPDATE messaging.outbox SET next_attempt_at=now()+interval '1 day' WHERE event_id=?",confirmed);
        customer.post(BOOKINGS+"/"+booking+"/cancel",Map.of("expectedVersion",1,"reason","Synthetic cancellation"),200);
        UUID cancelled=event(booking,"BookingCancelled");
        var mailbox=directory.resolve("mail");
        var env=new MockEnvironment().withProperty("app.public-base-url","http://localhost")
            .withProperty("APP_LOCAL_MAIL_DIR",mailbox.toString()).withProperty("app.env","local");
        var worker=DeliveryFixture.notices(api.context,env);

        Files.createFile(mailbox);
        drain(worker);
        assertThat(eventStatus(cancelled)).isEqualTo("PENDING");
        assertThat(db.queryForList("SELECT status FROM messaging.delivery_receipts WHERE event_id=? AND channel='LOCAL_MAIL'",
            String.class,cancelled)).containsExactly("FAILED","FAILED");
        var inbox=customer.get("/notifications?unread=true",200);
        assertThat(inbox.toString()).doesNotContain(PRIVATE,NOTE,"Synthetic cancellation",customer.email);
        String notice=id(inbox.at("/items/0"));
        stranger.post("/notifications/"+notice+"/read",null,404);
        customer.post("/notifications/"+notice+"/read",null,204);
        customer.post("/notifications/"+notice+"/read",null,204);
        assertThat(customer.get("/notifications?unread=true",200).path("items").size()).isZero();

        Files.delete(mailbox);
        DeliveryFixture.captureBeforeAcknowledging(env,confirmed,customerId,customer.email);
        Path alreadyCaptured=mailbox.resolve(confirmed+"-"+customerId+".eml");
        var capturedAt=Files.getLastModifiedTime(alreadyCaptured);
        db.update("""
            UPDATE messaging.outbox SET status='PROCESSING',lease_until=now()-interval '1 second',next_attempt_at=now(),attempts=1,
                version=version+1 WHERE event_id=?
            """,confirmed);
        db.update("UPDATE messaging.outbox SET next_attempt_at=now()-interval '1 second' WHERE event_id=?",cancelled);
        try (var pool=Executors.newVirtualThreadPerTaskExecutor()) {
            var first=pool.submit(worker::deliver);
            var second=pool.submit(worker::deliver);
            first.get(10,TimeUnit.SECONDS); second.get(10,TimeUnit.SECONDS);
        }
        assertThat(eventStatus(confirmed)).isEqualTo("SENT");
        assertThat(eventStatus(cancelled)).isEqualTo("SENT");
        assertThat(Files.getLastModifiedTime(alreadyCaptured)).isEqualTo(capturedAt);
        assertThat(Files.readString(alreadyCaptured)).contains("/notifications")
            .doesNotContain(PRIVATE,NOTE,"Original scope","Synthetic cancellation");
        assertThat(db.queryForObject("SELECT count(*) FROM messaging.notifications WHERE event_id IN (?,?)",Integer.class,
            confirmed,cancelled)).isEqualTo(4);
        assertThat(db.queryForObject("SELECT count(*) FROM messaging.delivery_receipts WHERE event_id IN (?,?) AND status='SENT'",
            Integer.class,confirmed,cancelled)).isEqualTo(8);
        var ordered=customer.get("/notifications?limit=1",200);
        assertThat(ordered.at("/items/0/type").asString()).isEqualTo("BookingCancelled");
        assertThat(ordered.at("/items/0/resourceType").asString()).isEqualTo("BOOKING");
        assertThat(provider.get("/notifications?limit=1",200).at("/items/0/resourceType").asString()).isEqualTo("PROVIDER_BOOKING");
        assertThat(ordered.at("/items/0/readAt").isString()).isTrue();
        assertThat(customer.get("/notifications?cursor="+ordered.path("nextCursor").asString(),200).at("/items/0/type").asString())
            .isEqualTo("BookingConfirmed");
        assertThat(customer.get(BOOKINGS+"/"+booking,200).path("status").asString()).isEqualTo("CANCELLED");

        Path broken=directory.resolve("broken");
        Files.createFile(broken);
        String second=id(customer.post(BOOKINGS,direct(offer(provider,true),address,start),201));
        provider.post(BOOKINGS+"/"+second+"/accept",V0,200);
        UUID terminal=event(second,"BookingConfirmed");
        db.update("UPDATE messaging.outbox SET attempts=5 WHERE event_id=?",terminal);
        drain(DeliveryFixture.notices(api.context,env.withProperty("APP_LOCAL_MAIL_DIR",broken.toString())));
        assertThat(eventStatus(terminal)).isEqualTo("DEAD");
        assertThat(db.queryForObject("SELECT last_error_code FROM messaging.outbox WHERE event_id=?",String.class,terminal))
            .isEqualTo("DELIVERY_FAILED");
        }

        private void drain(com.omnexa.gawamo.messaging.internal.NoticeWorker worker) {
        for (int batch=0;batch<32;batch++) {
            if (db.queryForObject("""
                SELECT count(*) FROM messaging.outbox WHERE status='PENDING' AND event_type NOT IN ('VERIFY_EMAIL','RESET_PASSWORD')
                AND next_attempt_at<=now()
                """,Integer.class)==0) return;
            worker.deliver();
        }
        throw new AssertionError("Notification queue did not drain");
        }

        private UUID event(String aggregate,String type) {
        return db.queryForObject("SELECT event_id FROM messaging.outbox WHERE aggregate_id=?::uuid AND event_type=?",UUID.class,aggregate,type);
        }

        private String eventStatus(UUID event) {
        return db.queryForObject("SELECT status FROM messaging.outbox WHERE event_id=?",String.class,event);
        }

    void browser(String password) throws Exception {
        var provider=provider();
        var alternative=provider();
        String fixed=offer(provider,true);
        offer(provider,false);
        offer(alternative,false);
        String alternateFixed=offer(alternative,true);
        String alternateProfile=id(alternative.get("/providers/me/profile",200));
        var operator=api.admin("ADMIN_PRIVACY");
        String request=id(customer.post("/me/privacy-requests",Map.of("kind","ACCESS","description","Synthetic access request"),201));
        Browser support;
        api.time().at(Instant.parse(start));
        try { support=api.admin("ADMIN_SUPPORT"); }
        finally { api.time().reset(); }
        var fixture=new HashMap<String,Object>(Map.of("customer",customer.email,"provider",provider.email,
            "alternative",alternative.email,"password",password,"fixed",fixed,"category",category,"day",day.toString(),
            "supportSession",support.cookie,"alternateFixed",alternateFixed,"alternateProfile",alternateProfile));
        fixture.put("privacy",Map.of("request",request,"session",operator.cookie));
        fixture.put("auditor",api.admin("ADMIN_AUDITOR").cookie);
        var input=api.json.writeValueAsBytes(fixture);
        var launcher=new ProcessBuilder("node","tests/booking.mjs").directory(new java.io.File("../web")).redirectErrorStream(true);
        launcher.environment().put("BOOKING_WEB_ORIGIN",IdentityIT.ORIGIN);
        var process=launcher.start();
        var notices=api.context.getBean(com.omnexa.gawamo.messaging.internal.NoticeWorker.class);
        var cash=api.context.getBean(CashEventWorker.class);
        var delivery=Executors.newSingleThreadScheduledExecutor();
        delivery.scheduleWithFixedDelay(notices::deliver,0,200,TimeUnit.MILLISECONDS);
        try {
            try (var stdin=process.getOutputStream()) { stdin.write(input); }
            var output=process.inputReader();
            var logs=CompletableFuture.supplyAsync(() -> output.lines().map(line -> {
                if (line.equals("Begin cash reconciliation")) {
                    delivery.scheduleWithFixedDelay(cash::deliver,0,200,TimeUnit.MILLISECONDS);
                }
                if (line.equals("Advance to booking start")) api.time().at(Instant.parse(start));
                return line;
            }).toList());
            assertThat(process.waitFor(2,TimeUnit.MINUTES)).isTrue();
            assertThat(process.exitValue()).as(String.join("%n",logs.get(5,TimeUnit.SECONDS))).isZero();
                assertThat(db.queryForObject("SELECT outcome FROM identity.privacy_requests WHERE id=? AND status='RESOLVED'",
                    String.class,UUID.fromString(request))).isEqualTo("HANDOFF");
        } finally {
            delivery.shutdownNow();
            assertThat(delivery.awaitTermination(5,TimeUnit.SECONDS)).isTrue();
            process.destroy();
        }
    }

    void direct() throws Exception {
        var p=provider();
        var offer=offer(p,true);
        var other=api.new Browser().active();
        var visitor=api.new Browser();
        var slots="/offerings/"+offer+"/slots?from="+day+"&to=";
        visitor.get(slots+day.plusDays(7),400);
        var result=visitor.get(slots+day.plusDays(1),200);
        assertThat(result.get("timeZone").asString()).isEqualTo("Asia/Manila");
        assertThat(result.get("items").size()).isEqualTo(5);
        assertThat(result.at("/items/0/startAt").asString()).isEqualTo(start);
        assertThat(result.at("/items/0/endAt").asString()).isEqualTo(end);
        p.write("PUT",SCHEDULE,schedule(),null,409);
        var invalid=new HashMap<>(schedule());
        invalid.put("expectedVersion",1);
        invalid.put("weekly",List.of(Map.of("dayOfWeek",1,"startLocal","09:00","endLocal","12:00"),
                Map.of("dayOfWeek",1,"startLocal","11:00","endLocal","13:00")));
        p.write("PUT",SCHEDULE,invalid,null,400);
        p.post(BOOKINGS,direct(offer,address(p),start),403);
        var input=direct(offer,address,start);
        other.post(BOOKINGS,input,404);
        var tampered=new HashMap<>(input);
        tampered.put("priceCentavos",1);
        customer.post(BOOKINGS,tampered,400);
        customer.write("POST",BOOKINGS,input,null,400);
        customer.post(BOOKINGS,direct(offer,address,day+"T01:15:00Z"),400);
        customer.post(BOOKINGS,direct(offer,address,day.plusDays(1)+"T01:00:00Z"),409);
        var key=UUID.randomUUID();
        var pending=customer.write("POST",BOOKINGS,input,key,201);
        assertThat(pending.get("status").asString()).isEqualTo("PENDING");
        assertThat(id(customer.write("POST",BOOKINGS,input,key,201))).isEqualTo(id(pending));
        assertThat(customer.write("POST",BOOKINGS,direct(offer,address,end),key,409).get("code").asString())
                .isEqualTo("IDEMPOTENCY_CONFLICT");
        String a=BOOKINGS+"/"+id(pending);
        String b=BOOKINGS+"/"+id(other.post(BOOKINGS,direct(offer,address(other),start),201));
        String adjacent=BOOKINGS+"/"+id(customer.post(BOOKINGS,direct(offer,address,end),201));
        assertThat(visitor.get(slots+day,200).get("items").size()).isEqualTo(5);
        visitor.get(a,401);
        other.get(a,404);
        ops.get(a,404);
        other.post(a+"/cancel",REASON,404);
        p.post(a+"/cancel",REASON,403);
        assertThat(p.get(a,200).toString()).doesNotContain(PRIVATE,NOTE,"address","note");
        assertThat(p.get(BOOKINGS+"?as=provider&status=PENDING",200).get("items").size()).isEqualTo(3);
        assertThat(customer.get(BOOKINGS+"?as=customer&limit=1",200).toString()).doesNotContain(PRIVATE,NOTE,"history");
        p.post(a+"/accept",V1,409);
        var edit=fields(true);
        edit.put("durationMinutes",90);
        edit.put("fixedPriceCentavos",90000);
        edit.put("title","New title");
        edit.put("expectedVersion",1);
        p.write("PATCH","/providers/me/offerings/"+offer,edit,null,200);
        assertThat(customer.post(BOOKINGS,input,409).get("code").asString()).isEqualTo("STALE_VERSION");
        var won=race(p,anotherSession(p),a,b,V0,"SLOT_UNAVAILABLE");
        var confirmed=won.result();
        String path=BOOKINGS+"/"+id(confirmed),lost=won.index()==0?b:a;
        assertThat(confirmed.toString()).contains(PRIVATE,NOTE,"Original title");
        assertThat(confirmed.get("priceCentavos").asLong()).isEqualTo(12345);
        assertThat(confirmed.get("endAt").asString()).isEqualTo(end);
        var remaining=p.get(lost,200);
        assertThat(remaining.get("status").asString()).isEqualTo("PENDING");
        assertThat(remaining.get("allowedActions").toString()).isEqualTo("[\"DECLINE\"]");
        assertThatThrownBy(() -> db.update("""
                INSERT INTO booking.reservations(booking_id,provider_id,start_at,end_at)
                SELECT id,provider_id,start_at,end_at FROM booking.bookings WHERE id=?
                """,UUID.fromString(lost.substring(10)))).isInstanceOfSatisfying(DataAccessException.class,
                e -> assertThat(((SQLException)e.getMostSpecificCause()).getSQLState()).isEqualTo("23P01"));
        assertThat(p.post(adjacent+"/accept",V0,200).get("status").asString()).isEqualTo("CONFIRMED");
        assertThat(visitor.get(slots+day,200).get("items").size()).isZero();
        p.write("PUT",SCHEDULE,Map.of("expectedVersion",1,"weekly",List.of(),"overrides",List.of()),null,409);
        assertThat(p.get(SCHEDULE,200).get("version").asInt()).isEqualTo(1);
        assertThat(p.post(lost+"/decline",REASON,200).get("status").asString()).isEqualTo("DECLINED");
        var cancel=Map.of("expectedVersion",1,"reason","Plans changed");
        var cancelled=p.post(path+"/cancel",cancel,200);
        assertThat(cancelled.toString()).doesNotContain(PRIVATE,NOTE);
        assertThat(cancelled.get("history").size()).isEqualTo(3);
        customer.post(adjacent+"/cancel",cancel,200);
        assertThat(visitor.get(slots+day,200).get("items").size()).isEqualTo(4);
        UUID booking=UUID.fromString(id(confirmed));
        assertThat(db.queryForList("SELECT event_type FROM messaging.outbox WHERE aggregate_id=?",String.class,booking))
                .containsExactlyInAnyOrder("BookingRequested","BookingConfirmed","BookingCancelled");
        assertThatThrownBy(() -> db.update("DELETE FROM booking.booking_history WHERE booking_id=?",booking))
                .isInstanceOf(DataAccessException.class);
    }

    private String job(Browser b,String location) throws Exception {
        return JOBS+"/"+id(b.post(JOBS,Map.of("categoryId",category,"addressId",location,"description","Clean windows",
                "windowStart",start,"windowEnd",day.plusDays(1)+"T04:00:00Z"),201));
    }

    private Map<String,Object> bid(String offer,int price) {
        return new HashMap<>(Map.of("offeringId",offer,"amountCentavos",price,"scope","Windows only","startAt",start,"endAt",end));
    }

    void completionLifecycle() throws Exception {
        var directProvider=provider();
        var quoteProvider=provider();
        String fixedOffer=offer(directProvider,true);
        String directPath=BOOKINGS+"/"+id(customer.post(BOOKINGS,direct(fixedOffer,address,start),201));
        directProvider.post(directPath+"/accept",V0,200);
        var nextRequest=direct(fixedOffer,address,day+"T02:00:00Z");
        String pendingPath=BOOKINGS+"/"+id(customer.post(BOOKINGS,nextRequest,201));
        assertThat(directProvider.get(pendingPath,200).get("allowedActions").toString()).contains("ACCEPT");
        var profile=directProvider.get("/providers/me/profile",200);
        String providerPath="/providers/"+id(profile);
        var visitor=api.new Browser();
        visitor.get(providerPath,200);
        ops.post("/admin"+providerPath+"/suspend",Map.of("expectedVersion",profile.get("version").asLong(),
            "reason","Synthetic existing-work safety check"),200);
        visitor.get(providerPath,404);
        customer.post(BOOKINGS,nextRequest,404);
        assertThat(directProvider.get(pendingPath,200).get("allowedActions").toString()).doesNotContain("ACCEPT");
        directProvider.post(pendingPath+"/accept",V0,409);
        String quoteOffer=offer(quoteProvider,false);
        String quote=id(quoteProvider.post(job(customer,address)+"/quotes",bid(quoteOffer,22500),201));
        var quoted=customer.post("/quotes/"+quote+"/accept",ACCEPT,200);
        String quotePath=BOOKINGS+"/"+id(quoted);

        api.time().at(Instant.parse(start).minusSeconds(1));
        directProvider=anotherSession(directProvider);
        quoteProvider=anotherSession(quoteProvider);
        var buyer=anotherSession(customer);
        assertThat(directProvider.get(directPath,200).get("allowedActions").toString()).doesNotContain("START");
        directProvider.post(directPath+"/start",V1,409);
        api.time().at(Instant.parse(start));
        finishBooking(buyer,directProvider,directPath,1);
        finishBooking(buyer,quoteProvider,quotePath,quoted.get("version").asInt());
    }

    private void finishBooking(Browser buyer,Browser provider,String path,int version) throws Exception {
        var expected=Map.of("expectedVersion",version);
        var booking=UUID.fromString(path.substring(path.lastIndexOf('/')+1));
        assertThat(provider.get(path,200).get("allowedActions").toString()).contains("START");
        buyer.post(path+"/start",expected,403);
        var key=UUID.randomUUID();
        assertThat(provider.write("POST",path+"/start",expected,key,200).get("status").asString()).isEqualTo("IN_PROGRESS");
        assertThat(provider.write("POST",path+"/start",expected,key,200).get("version").asInt()).isEqualTo(version+1);
        buyer.post(path+"/cancel",Map.of("expectedVersion",version+1,"reason","Cannot cancel started work"),409);
        assertThat(provider.get(path,200).toString()).contains(PRIVATE,"REQUEST_COMPLETION");
        var requested=provider.post(path+"/request-completion",Map.of("expectedVersion",version+1,"note","Work finished"),200);
        assertThat(requested.get("status").asString()).isEqualTo("COMPLETION_REQUESTED");
        assertThat(requested.get("history").toString()).contains("Work finished");
        assertThat(db.queryForObject("SELECT active FROM booking.reservations WHERE booking_id=?",Boolean.class,booking)).isTrue();
        long price=requested.get("priceCentavos").asLong();
        String cash=path+"/cash";
        var report=Map.of("expectedVersion",0,"reportedCentavos",price);
        var history=api.owner();
        Long before=history.queryForObject("SELECT count(*) FROM payments.cash_history WHERE booking_id=?",Long.class,booking);
        buyer.post(cash+"/report",report,403);
        var reportKey=UUID.randomUUID();
        assertThat(provider.write("POST",cash+"/report",Map.of("expectedVersion",0,"reportedCentavos",price+1),reportKey,409)
            .get("code").asString()).isEqualTo("CASH_AMOUNT_MISMATCH");
        assertThat(history.queryForObject("SELECT count(*) FROM payments.cash_history WHERE booking_id=?",Long.class,booking))
            .isEqualTo(before);
        assertThat(provider.write("POST",cash+"/report",report,reportKey,200).get("status").asString()).isEqualTo("CASH_REPORTED");
        assertThat(provider.write("POST",cash+"/report",report,reportKey,200).get("version").asLong()).isEqualTo(1);
        buyer.post(cash+"/confirm",V1,409);
        var acknowledgement=Map.of("expectedVersion",version+2);
        provider.post(path+"/confirm-completion",acknowledgement,403);
        api.owner().update("UPDATE booking.bookings SET hold_flag=true WHERE id=?",booking);
        try {
            assertThat(buyer.get(path,200).get("allowedActions").size()).isZero();
            buyer.post(path+"/confirm-completion",acknowledgement,409);
        } finally {
            api.owner().update("UPDATE booking.bookings SET hold_flag=false WHERE id=?",booking);
        }
        assertThat(buyer.get(path,200).get("allowedActions").toString()).contains("CONFIRM_COMPLETION");
        assertThat(buyer.post(path+"/confirm-completion",acknowledgement,200).get("status").asString()).isEqualTo("COMPLETED");
        provider.post(cash+"/confirm",V1,403);
        assertThat(buyer.post(cash+"/confirm",V0,409).get("code").asString()).isEqualTo("STALE_VERSION");
        var confirmKey=UUID.randomUUID();
        assertThat(buyer.write("POST",cash+"/confirm",V1,confirmKey,200).get("status").asString()).isEqualTo("CASH_CONFIRMED");
        assertThat(buyer.write("POST",cash+"/confirm",V1,confirmKey,200).get("version").asLong()).isEqualTo(2);
        assertThat(db.queryForObject("SELECT active FROM booking.reservations WHERE booking_id=?",Boolean.class,booking)).isFalse();
        assertThat(db.queryForList("SELECT event_type FROM messaging.outbox WHERE aggregate_id=? AND event_type IN ('BookingStarted','BookingCompletionRequested','BookingCompleted')",
            String.class,booking)).containsExactlyInAnyOrder("BookingStarted","BookingCompletionRequested","BookingCompleted");
        assertThat(db.queryForList("SELECT to_status FROM booking.booking_history WHERE booking_id=? AND version>? ORDER BY version",
            String.class,booking,version)).containsExactly("IN_PROGRESS","COMPLETION_REQUESTED","COMPLETED");
    }

    void quotes() throws Exception {
        var p=provider();
        var q=provider();
        String first=offer(p,false),second=offer(q,false);
        String job=job(customer,address), quotes=job+"/quotes";
        String mine=job(p,address(p));
        p.post(mine+"/quotes",bid(first,12500),403);
        assertThat(p.get(JOBS+"?as=provider&categoryId="+category,200).get("items").size()).isEqualTo(1);
        assertThat(p.get(job,200).toString()).contains("SUBMIT_QUOTE").doesNotContain(PRIVATE,"address","quoteCount");
        assertThat(customer.get(JOBS+"?as=customer",200).toString()).contains(PRIVATE);
        var stranger=api.new Browser().active();
        stranger.get(job,404);
        stranger.get(quotes,404);
        stranger.post(job+"/close",REASON,404);
        p.post(quotes,bid(second,25000),404);
        p.post(quotes,bid(first,10000001),400);
        var wrong=bid(first,500);
        wrong.put("endAt",day+"T02:10:00Z");
        p.post(quotes,wrong,400);
        String old="/quotes/"+id(p.post(quotes,bid(first,20000),201));
        p.post(quotes,bid(first,20000),409);
        q.post(old+"/withdraw",V0,404);
        p.post(old+"/withdraw",V0,200);
        String a="/quotes/"+id(p.post(quotes,bid(first,22500),201));
        String b="/quotes/"+id(q.post(quotes,bid(second,25000),201));
        assertThat(p.get(quotes,200).toString()).doesNotContain("25000");
        assertThat(q.get(quotes,200).get("items").size()).isEqualTo(1);
        assertThat(customer.get(quotes,200).get("items").size()).isEqualTo(3);
        assertThat(p.get(job,200).get("allowedActions").size()).isZero();
        stranger.post(a+"/accept",ACCEPT,404);
        customer.post(a+"/accept",Map.of("expectedVersion",0,"requestVersion",1),409);
        var win=race(customer,anotherSession(customer),a,b,ACCEPT,"REQUEST_ALREADY_BOOKED");
        var booking=win.result();
        assertThat(booking.toString()).contains(PRIVATE,"Windows only");
        assertThat(booking.get("priceCentavos").asInt()).isEqualTo(win.index()==0?22500:25000);
        assertThat(customer.get(job,200).get("status").asString()).isEqualTo("BOOKED");
        p.get(job,404);
        q.get(job,404);
        assertThat(q.get(quotes,200).get("items").size()).isEqualTo(1);
        String confirmed=BOOKINGS+"/"+id(booking);
        (win.index()==0?q:p).get(confirmed,404);
        assertThat((win.index()==0?p:q).get(confirmed,200).toString()).contains(PRIVATE);
        var request=UUID.fromString(booking.get("requestId").asString());
        assertThat(db.queryForList("SELECT status FROM booking.quotes WHERE request_id=?",String.class,request))
                .containsExactlyInAnyOrder("ACCEPTED","REJECTED","WITHDRAWN");
        assertThat(db.queryForObject("SELECT count(*) FROM booking.bookings WHERE request_id=?",Integer.class,request)).isOne();
        assertThat(db.queryForObject("""
                SELECT count(*) FROM messaging.outbox WHERE aggregate_id IN
                    (SELECT id FROM booking.quotes WHERE request_id=?) AND event_type IN ('QuoteRejected','QuoteAccepted')
                """,Integer.class,request)).isEqualTo(2);
        customer.post(confirmed+"/cancel",REASON,200);
        String close=job(customer,address);
        p.post(close+"/quotes",bid(first,10000000),201);
        customer.post(close+"/close",REASON,200);
        assertThat(p.get(close+"/quotes",200).at("/items/0/status").asString()).isEqualTo("REJECTED");
        p.get(close,404);
    }

        void competingCustomers() throws Exception {
        var provider=provider();
        var another=api.new Browser().active();
        String service=offer(provider,false);
        String first=job(customer,address), second=job(another,address(another));
        String left="/quotes/"+id(provider.post(first+"/quotes",bid(service,12500),201));
        String right="/quotes/"+id(provider.post(second+"/quotes",bid(service,15000),201));
        var profile=provider.get("/providers/me/profile",200);
        String admin="/admin/providers/"+id(profile);
        long version=profile.get("version").asLong();
        ops.post(admin+"/suspend",Map.of("expectedVersion",version,"reason","Synthetic review"),200);
        assertThat(customer.get(first+"/quotes",200).at("/items/0/allowedActions").size()).isZero();
        customer.post(left+"/accept",ACCEPT,404);
        ops.post(admin+"/reinstate",Map.of("expectedVersion",version+1,"reason","Review complete"),200);
        var winner=race(customer,another,left,right,ACCEPT,"SLOT_UNAVAILABLE");
        var loser=winner.index()==0?another:customer;
        String open=winner.index()==0?second:first;
        assertThat(loser.get(open,200).get("status").asString()).isEqualTo("OPEN");
        var quote=loser.get(open+"/quotes",200).at("/items/0");
        assertThat(quote.get("status").asString()).isEqualTo("SUBMITTED");
        assertThat(quote.get("allowedActions").size()).isZero();
        var quoteId=UUID.fromString(id(quote));
        assertThat(db.queryForList("SELECT to_status FROM booking.quote_history WHERE quote_id=?",String.class,quoteId))
            .containsExactly("SUBMITTED");
        assertThat(db.queryForList("SELECT event_type FROM messaging.outbox WHERE aggregate_id=?",String.class,quoteId))
            .containsExactly("QuoteSubmitted");
        assertThat(db.queryForObject("SELECT count(*) FROM booking.bookings WHERE provider_id=?",Integer.class,
            UUID.fromString(id(profile)))).isOne();
        }

        void timeBoundaries() throws Exception {
        var p=provider();
        String fixed=offer(p,true);
        var visitor=api.new Browser();
        String slots="/offerings/"+fixed+"/slots?from="+day+"&to="+day;
        var at=Instant.parse(start);
        api.time().at(at.minus(Duration.ofDays(30)).minusSeconds(1));
        assertThat(visitor.get(slots,200).get("items").size()).isZero();
        api.time().at(at.minus(Duration.ofDays(30)));
        assertThat(visitor.get(slots,200).get("items").size()).isOne();
        api.time().at(at.minusSeconds(7200));
        var buyer=anotherSession(customer);
        var provider=anotherSession(p);
        var create=direct(fixed,address,start);
        var pending=buyer.post(BOOKINGS,create,201);
        String path=BOOKINGS+"/"+id(pending);
        assertThat(pending.get("expiresAt").asString()).isEqualTo(start);
        assertThat(visitor.get(slots,200).get("items").size()).isEqualTo(5);
        api.time().at(at.minusSeconds(7199));
        buyer.post(BOOKINGS,create,409);
        assertThat(visitor.get(slots,200).get("items").size()).isEqualTo(4);
        provider.post(path+"/accept",V0,200);
        api.time().at(at.plusSeconds(1));
        var late=anotherSession(customer);
        var cancel=Map.of("expectedVersion",1,"reason","Work has not started");
        var booking=UUID.fromString(id(pending));
        api.owner().update("UPDATE booking.bookings SET hold_flag=true WHERE id=?",booking);
        assertThat(late.get(path,200).get("allowedActions").size()).isZero();
        late.post(path+"/cancel",cancel,409);
        api.owner().update("UPDATE booking.bookings SET hold_flag=false WHERE id=?",booking);
        late.post(path+"/cancel",cancel,200);
        assertThat(db.queryForObject("SELECT active FROM booking.reservations WHERE booking_id=?",Boolean.class,booking)).isFalse();
        api.time().at(at.plus(Duration.ofDays(1)));
        assertThat(visitor.get(slots,200).get("items").size()).isZero();
    }

    void expiry() throws Exception {
        var p=provider();
        String fixed=offer(p,true),custom=offer(p,false);
        var create=direct(fixed,address,start);
        var pending=customer.post(BOOKINGS,create,201);
        var booking=BOOKINGS+"/"+id(pending);
        assertThat(Duration.between(Instant.now(),Instant.parse(pending.get("expiresAt").asString())).toMinutes()).isBetween(1439L,1440L);
        var job=job(customer,address);
        var q=p.post(job+"/quotes",bid(custom,123),201);
        var quote="/quotes/"+id(q);
        assertThat(Duration.between(Instant.now(),Instant.parse(q.get("expiresAt").asString())).toMinutes()).isBetween(1439L,1440L);
        assertThat(Duration.between(Instant.now(),Instant.parse(customer.get(job,200).get("expiresAt").asString())).toMinutes())
                .isBetween(4319L,4320L);
        // Use application time alone. PostgreSQL still sees future deadlines and the worker is paused.
        api.time().at(Instant.parse(q.get("expiresAt").asString()).plusSeconds(1));
        p.login();
        customer.login();
        assertThat(p.get(booking,200).get("allowedActions").size()).isZero();
        assertThat(p.post(booking+"/accept",V0,409).get("code").asString()).isEqualTo("INVALID_TRANSITION");
        assertThat(customer.post(quote+"/accept",ACCEPT,409).get("code").asString()).isEqualTo("QUOTE_EXPIRED");
        assertThat(p.get(booking,200).at("/history/1/toStatus").asString()).isEqualTo("EXPIRED");
        var another=p.post(job+"/quotes",bid(custom,456),201);
        var request=UUID.fromString(another.get("requestId").asString());
        api.time().at(Instant.parse(customer.get(job,200).get("expiresAt").asString()));
        customer.login();
        customer.post(job+"/close",REASON,409);
        assertThat(db.queryForList("SELECT status FROM booking.quotes WHERE request_id=?",String.class,request))
                .containsExactly("EXPIRED","EXPIRED");
        assertThat(db.queryForList("""
                SELECT event_type FROM messaging.outbox WHERE aggregate_id IN (?,?,?,?) AND event_type LIKE '%Expired'
                """,String.class,request,UUID.fromString(id(pending)),UUID.fromString(id(q)),UUID.fromString(id(another))))
                .containsExactlyInAnyOrder("BookingExpired","QuoteExpired","QuoteExpired","JobRequestExpired");
        api.time().reset();
        customer.login();
        var cancel=customer.post(BOOKINGS,create,201);
        customer.post(BOOKINGS+"/"+id(cancel)+"/cancel",REASON,200);
    }
}
