package com.omnexa.gawamo.booking.internal;

import java.time.Instant;
import java.util.*;
import org.springframework.jdbc.core.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import com.omnexa.gawamo.catalog.api.Offerings;
import com.omnexa.gawamo.identity.api.Actor;
import com.omnexa.gawamo.providers.api.ProviderCatalog;
import com.omnexa.gawamo.shared.web.*;
import static java.sql.Timestamp.from;
import static com.omnexa.gawamo.booking.internal.BookingPolicy.*;
import static com.omnexa.gawamo.shared.web.Failure.*;

@Service
class Quotes {
    record Create(UUID offeringId,Long amountCentavos,String scope,String startAt,String endAt) {}
    record Accept(Long expectedVersion,Long requestVersion) {}
    record View(UUID id,UUID requestId,Offerings.ProviderSummary provider,UUID offeringId,long amountCentavos,String scope,
                Instant startAt,Instant endAt,String currency,String status,Instant expiresAt,long version,List<String> allowedActions) {}
    private record Bid(UUID id,UUID job,UUID provider,String name,UUID offering,String title,long amount,String scope,
                       Instant start,Instant end,String status,Instant expires,long version,boolean verified) {
        void live(Requests.Job request,Instant now) {
            if (status.equals("EXPIRED")) throw new Failure(409,"QUOTE_EXPIRED");
            if (!status.equals("SUBMITTED")) throw conflict();
            if (!now.isBefore(expires) || request.state(now)==Requests.State.EXPIRED)
                throw new Deadlines.Due(job,false,"QUOTE_EXPIRED");
        }
    }
    private static final String SELECT="""
            SELECT q.*,EXISTS(SELECT FROM %s p WHERE p.id=q.provider_id) AS verified FROM booking.quotes q
            """.formatted(ProviderCatalog.PUBLIC_PROFILES);
    private static final RowMapper<Bid> BID=(r,n) -> new Bid(r.getObject("id",UUID.class),r.getObject("request_id",UUID.class),
            r.getObject("provider_id",UUID.class),r.getString("provider_name"),r.getObject("offering_id",UUID.class),
            r.getString("service_title_snapshot"),r.getLong("amount_centavos"),r.getString("scope"),
            r.getTimestamp("start_at").toInstant(),r.getTimestamp("end_at").toInstant(),r.getString("status"),
            r.getTimestamp("expires_at").toInstant(),r.getLong("version"),r.getBoolean("verified"));

    private final JdbcTemplate db;
    private final BookingPolicy policy;
    private final Calendars calendars;
    private final Offerings offerings;
    private final Requests requests;
    private final Bookings bookings;
    private final Transitions transitions;

    Quotes(JdbcTemplate db,BookingPolicy policy,Calendars calendars,Offerings offerings,Requests requests,
           Bookings bookings,Transitions transitions) {
        this.db=db; this.policy=policy; this.calendars=calendars; this.offerings=offerings; this.requests=requests;
        this.bookings=bookings; this.transitions=transitions;
    }

    private Bid get(UUID id,boolean lock) {
        return db.query(SELECT+" WHERE q.id=?"+(lock?" FOR UPDATE OF q":""),BID,id).stream()
                .findFirst().orElseThrow(Failure::missing);
    }

    private View view(Bid bid,Requests.Job job,boolean own,Instant now) {
        String status=bid.status();
        List<String> actions=List.of();
        if (status.equals("SUBMITTED")) {
            if (!now.isBefore(bid.expires()) || job.state(now)==Requests.State.EXPIRED) status="EXPIRED";
            else if (own) actions=List.of("WITHDRAW");
                else if (bid.verified() && offerings.bookable(bid.offering(),bid.provider(),job.category(),job.area(),Offerings.PriceMode.QUOTE)
                    && calendars.available(bid.provider(),bid.start(),bid.end()))
                actions=List.of("ACCEPT");
        }
        var provider=new Offerings.ProviderSummary(bid.provider(),bid.name(),null,bid.verified());
        return new View(bid.id(),bid.job(),provider,bid.offering(),bid.amount(),bid.scope(),bid.start(),bid.end(),"PHP",
                status,bid.expires(),bid.version(),actions);
    }

    View own(Actor actor,UUID id) {
        var bid=get(id,false);
        if (!requests.provider(actor).equals(bid.provider())) throw missing();
        return view(bid,requests.get(bid.job(),false),true,policy.now());
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Page<View> list(Actor actor,UUID id,String cursor,int limit) {
        var job=requests.get(id,false);
        Instant now=policy.now();
        boolean customer=actor.id().equals(job.owner());
        if (customer) job.requireOwner(actor);
        UUID provider=customer?null:requests.provider(actor);
        if (!customer && !requests.eligible(actor,job,provider,now) && !db.queryForObject("""
                SELECT EXISTS(SELECT FROM booking.quotes WHERE request_id=? AND provider_id=?)
                """,Boolean.class,id,provider)) throw missing();
        return Page.query(db,SELECT+" WHERE q.request_id=? AND (?::uuid IS NULL OR q.provider_id=?)",
                BID,cursor,limit,id,provider,provider).map(q -> view(q,job,!customer,now));
    }

    private Offerings.Offering offer(Requests.Job job,UUID provider,UUID id) {
        var offer=offerings.lockPublished(id);
        if (!provider.equals(offer.provider().id())) throw missing();
        if (offer.priceMode()!=Offerings.PriceMode.QUOTE || !offer.categoryId().equals(job.category())
                || !offer.areaIds().contains(job.area())) throw conflict();
        calendars.lock(provider);
        return offer;
    }

    UUID submit(Actor actor,UUID request,Create body) {
        var job=requests.get(request,true);
        UUID provider=requests.provider(actor);
        if (job.owner().equals(actor.id())) throw forbidden();
        if (!requests.eligible(actor,job,provider,Instant.MIN)) throw missing();
        job.requireOpen(policy.now(),false);
        var offer=offer(job,provider,body.offeringId());
        Instant start=utc(body.startAt()),end=utc(body.endAt());
        check(!start.isBefore(job.start()) && !end.isAfter(job.end()) && body.amountCentavos()!=null
                && body.amountCentavos()>0 && body.amountCentavos()<=10_000_000L);
        calendars.requireSlot(provider,start,end,true);
        var now=policy.now();
        job.requireOpen(now,false);
        transitions.remaining(request,now,false,null);
        UUID id=db.queryForObject("""
                INSERT INTO booking.quotes(request_id,provider_id,offering_id,provider_name,service_title_snapshot,
                    amount_centavos,scope,start_at,end_at,status,expires_at)
                VALUES(?,?,?,?,?,?,?,?,?,'SUBMITTED',?) RETURNING id
                """,UUID.class,request,provider,offer.id(),offer.provider().publicName(),offer.title(),body.amountCentavos(),
                text(body.scope(),2000),from(start),from(end),from(expires(now,policy.quoteTtl,start)));
        transitions.quote(id,"SUBMITTED",0,actor.id(),now);
        return id;
    }

    // Discover the immutable parent ID first. Always lock request → quote → catalog → calendar.
    private Requests.Job parent(UUID id) {
        UUID request=db.queryForList("SELECT request_id FROM booking.quotes WHERE id=?",UUID.class,id)
                .stream().findFirst().orElseThrow(Failure::missing);
        return requests.get(request,true);
    }

    UUID withdraw(Actor actor,UUID id,Long expected) {
        var job=parent(id);
        var q=get(id,true);
        if (!requests.provider(actor).equals(q.provider())) throw missing();
        var now=policy.now();
        q.live(job,now);
        job.requireOpen(now,false);
        version(expected,q.version());
        transitions.quote(id,"WITHDRAWN",q.version()+1,actor.id(),now);
        return id;
    }

    UUID accept(Actor actor,UUID id,Accept body) {
        var job=parent(id);
        job.requireOwner(actor);
        var q=get(id,true);
        var now=policy.now();
        if (job.status()==Requests.State.BOOKED) throw new Failure(409,"REQUEST_ALREADY_BOOKED");
        q.live(job,now);
        job.requireOpen(now,true);
        version(body.expectedVersion(),q.version());
        version(body.requestVersion(),job.version());
        offer(job,q.provider(),q.offering());
        q.live(job,policy.now());
        calendars.requireSlot(q.provider(),q.start(),q.end(),false);
        now=policy.now();
        q.live(job,now);
        transitions.quote(id,"ACCEPTED",q.version()+1,actor.id(),now);
        transitions.remaining(job.id(),now,false,actor.id());
        transitions.request(job.id(),"BOOKED",job.version()+1,actor.id(),null,id,now);
        return bookings.create(actor,new Bookings.Terms(q.provider(),q.name(),job.category(),null,job.id(),id,
                q.title(),q.scope(),q.amount(),job.area(),job.address(),q.start(),q.end(),null),now);
    }
}
