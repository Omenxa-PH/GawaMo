package com.omnexa.gawamo;

import java.net.http.HttpResponse;
import java.sql.SQLException;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import com.omnexa.gawamo.IdentityIT.Browser;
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
    private static String address(Browser b) throws Exception {
        return id(b.post("/me/addresses",Map.of("label","Home","line1",PRIVATE,"areaId",AREA),201));
    }

    private Browser provider() throws Exception {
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

    private String offer(Browser p,boolean fixed) throws Exception {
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

    private Map<String,Object> direct(String offer,String location,String at) {
        return new HashMap<>(Map.of("offeringId",offer,"addressId",location,"startAt",at,"notes",NOTE,"offerVersion",1));
    }

    void browser(String password) throws Exception {
        var provider=provider();
        var alternative=provider();
        String fixed=offer(provider,true);
        offer(provider,false);
        offer(alternative,false);
        var input=api.json.writeValueAsBytes(Map.of("customer",customer.email,"provider",provider.email,
                "alternative",alternative.email,"password",password,"fixed",fixed,"category",category,"day",day.toString()));
        var process=new ProcessBuilder("node","tests/booking.mjs").directory(new java.io.File("../web"))
            .redirectErrorStream(true).start();
        try {
            try (var stdin=process.getOutputStream()) { stdin.write(input); }
            var output=process.inputReader();
            var logs=CompletableFuture.supplyAsync(() -> output.lines().toList());
            assertThat(process.waitFor(2,TimeUnit.MINUTES)).isTrue();
            assertThat(process.exitValue()).as(String.join("%n",logs.get(5,TimeUnit.SECONDS))).isZero();
        } finally {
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
