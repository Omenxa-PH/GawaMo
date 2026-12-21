package com.omnexa.gawamo.booking.internal;

import java.time.Instant;
import java.util.*;
import org.springframework.jdbc.core.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import tools.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.omnexa.gawamo.catalog.api.*;
import com.omnexa.gawamo.identity.api.*;
import com.omnexa.gawamo.identity.api.ServiceAddresses.Address;
import com.omnexa.gawamo.providers.api.ProviderCatalog;
import com.omnexa.gawamo.shared.web.*;
import static java.sql.Timestamp.from;
import static com.omnexa.gawamo.booking.internal.BookingPolicy.*;
import static com.omnexa.gawamo.shared.web.Failure.*;

@Service
class Requests {
    enum State { OPEN, BOOKED, CLOSED, EXPIRED }
    record Create(UUID categoryId,String description,String windowStart,String windowEnd,UUID addressId) {}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record View(UUID id,UUID categoryId,String description,Instant windowStart,Instant windowEnd,UUID areaId,
                State status,Instant expiresAt,Instant createdAt,long version,Integer quoteCount,UUID acceptedQuoteId,
                Address address,List<String> allowedActions) {}
    record Job(UUID id,UUID owner,UUID category,UUID area,String description,Instant start,Instant end,State status,
               Instant expires,Instant created,long version,UUID winner,String address) {
        State state(Instant now) { return status==State.OPEN && !now.isBefore(expires)?State.EXPIRED:status; }
        void requireOwner(Actor actor) {
            if (!actor.id().equals(owner) || !actor.roles().contains("CUSTOMER")) throw missing();
        }
        void requireOpen(Instant now,boolean accepting) {
            if (status==State.BOOKED && accepting) throw new Failure(409,"REQUEST_ALREADY_BOOKED");
            if (status!=State.OPEN) throw conflict();
            if (!now.isBefore(expires)) throw new Deadlines.Due(id,false,"INVALID_TRANSITION");
        }
    }
    private static final RowMapper<Job> JOB=(r,n) -> new Job(r.getObject("id",UUID.class),
            r.getObject("customer_user_id",UUID.class),r.getObject("category_id",UUID.class),r.getObject("area_id",UUID.class),
            r.getString("description"),r.getTimestamp("window_start").toInstant(),r.getTimestamp("window_end").toInstant(),
            State.valueOf(r.getString("status")),r.getTimestamp("expires_at").toInstant(),r.getTimestamp("created_at").toInstant(),
            r.getLong("version"),r.getObject("accepted_quote_id",UUID.class),r.getString("address_snapshot_json"));
    private final JdbcTemplate db;
    private final BookingPolicy policy;
    private final ProviderCatalog providers;
    private final Categories categories;
    private final ServiceAddresses addresses;
    private final Transitions transitions;
    private final JsonMapper json;

    Requests(JdbcTemplate db,BookingPolicy policy,ProviderCatalog providers,Categories categories,ServiceAddresses addresses,
             Transitions transitions,JsonMapper json) {
        this.db=db; this.policy=policy; this.providers=providers; this.categories=categories;
        this.addresses=addresses; this.transitions=transitions; this.json=json;
    }

    Job get(UUID id,boolean lock) {
        return db.query("SELECT * FROM booking.job_requests WHERE id=?"+(lock?" FOR UPDATE":""),JOB,id)
                .stream().findFirst().orElseThrow(Failure::missing);
    }

    UUID provider(Actor actor) {
        if (!actor.roles().contains("PROVIDER")) throw missing();
        return providers.owner(actor.id(),false).id();
    }

    boolean eligible(Actor actor,Job job,UUID provider,Instant now) {
        return !actor.id().equals(job.owner()) && categories.localCatalog() && job.state(now)==State.OPEN
                && db.queryForObject("SELECT EXISTS(SELECT FROM "+Offerings.QUOTE_COVERAGE+
                " WHERE provider_id=? AND category_id=? AND area_id=?)",Boolean.class,provider,job.category(),job.area());
    }

    private View view(Job j,UUID provider,Instant now) {
        boolean own=provider==null;
        State state=j.state(now);
        Integer count=own?db.queryForObject("SELECT count(*) FROM booking.quotes WHERE request_id=?",Integer.class,j.id()):null;
        List<String> actions=List.of();
        if (state==State.OPEN) {
            if (own) actions=List.of("CLOSE");
            else if (!db.queryForObject("""
                    SELECT EXISTS(SELECT FROM booking.quotes WHERE request_id=? AND provider_id=?
                                  AND status='SUBMITTED' AND expires_at>?)
                    """,Boolean.class,j.id(),provider,from(now))) actions=List.of("SUBMIT_QUOTE");
        }
        return new View(j.id(),j.category(),j.description(),j.start(),j.end(),j.area(),state,j.expires(),j.created(),j.version(),
                count,own?j.winner():null,own?json.readValue(j.address(),Address.class):null,actions);
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public View detail(Actor actor,UUID id) {
        Job job=get(id,false);
        Instant now=policy.now();
        if (actor.id().equals(job.owner())) {
            job.requireOwner(actor);
            return view(job,null,now);
        }
        UUID provider=provider(actor);
        if (!eligible(actor,job,provider,now)) throw missing();
        return view(job,provider,now);
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Page<View> list(Actor actor,boolean customer,State filter,UUID category,String cursor,int limit) {
        var now=policy.now();
        UUID provider=customer?null:provider(actor);
        String state=filter==null?null:filter.name();
        String criteria=customer?"customer_user_id=?":"""
                customer_user_id<>? AND status='OPEN' AND expires_at>? AND ? AND EXISTS(
                    SELECT FROM %s c WHERE c.provider_id=? AND c.category_id=j.category_id AND c.area_id=j.area_id)
                """.formatted(Offerings.QUOTE_COVERAGE);
        List<Object> args=new ArrayList<>();
        Collections.addAll(args,actor.id());
        if (!customer) Collections.addAll(args,from(now),categories.localCatalog(),provider);
        Collections.addAll(args,category,category,state,from(now),state);
        return Page.query(db,"SELECT * FROM booking.job_requests j WHERE "+criteria+"""
                 AND (?::uuid IS NULL OR category_id=?)
                 AND (?::text IS NULL OR CASE WHEN status='OPEN' AND expires_at<=? THEN 'EXPIRED' ELSE status END=?)
                """,JOB,cursor,limit,args.toArray()).map(j -> view(j,provider,now));
    }

    UUID open(Actor actor,Create input) {
        categories.requireBookable(input.categoryId());
        var address=addresses.snapshot(actor.id(),input.addressId());
        Instant start=utc(input.windowStart()),end=utc(input.windowEnd()),now=policy.now();
        check(start.isAfter(now) && end.isAfter(start));
        UUID id=db.queryForObject("""
                INSERT INTO booking.job_requests(customer_user_id,category_id,area_id,address_snapshot_json,
                    description,window_start,window_end,status,expires_at)
                VALUES(?,?,?,?::jsonb,?,?,?,'OPEN',?) RETURNING id
                """,UUID.class,actor.id(),input.categoryId(),address.areaId(),json.writeValueAsString(address),
                text(input.description(),2000),from(start),from(end),from(expires(now,policy.requestTtl,end)));
        transitions.request(id,"OPEN",0,actor.id(),null,null,now);
        return id;
    }

    UUID close(Actor actor,UUID id,Bookings.Reason body) {
        Job job=get(id,true);
        job.requireOwner(actor);
        Instant now=policy.now();
        job.requireOpen(now,false);
        version(body.expectedVersion(),job.version());
        transitions.request(id,"CLOSED",job.version()+1,actor.id(),text(body.reason(),500),null,now);
        transitions.remaining(id,now,false,actor.id());
        return id;
    }
}
