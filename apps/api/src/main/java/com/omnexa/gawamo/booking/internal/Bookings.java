package com.omnexa.gawamo.booking.internal;

import java.sql.*;
import java.time.Instant;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import tools.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.annotation.*;
import com.omnexa.gawamo.booking.api.BookingReviews;
import com.omnexa.gawamo.catalog.api.Offerings;
import com.omnexa.gawamo.identity.api.*;
import com.omnexa.gawamo.identity.api.ServiceAddresses.Address;
import com.omnexa.gawamo.providers.api.ProviderCatalog;
import com.omnexa.gawamo.shared.web.*;
import static java.sql.Timestamp.from;
import static com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL;
import static com.omnexa.gawamo.booking.internal.BookingPolicy.*;
import static com.omnexa.gawamo.shared.web.Failure.*;

@Service
class Bookings {
    enum Status { PENDING, CONFIRMED, DECLINED, EXPIRED, CANCELLED, IN_PROGRESS, COMPLETION_REQUESTED, COMPLETED }
    enum Action { ACCEPT, DECLINE, CANCEL, START, REQUEST_COMPLETION, CONFIRM_COMPLETION, REVIEW }
    record Create(UUID offeringId,UUID addressId,String startAt,String notes,Long offerVersion) {}
    record Expected(Long expectedVersion) {}
    record Reason(Long expectedVersion,String reason) {}
    record Completion(Long expectedVersion,String note) {}
    @JsonInclude(NON_NULL)
    record Summary(UUID id,Status status,String initiatedVia,UUID providerId,String providerName,String customerDisplayName,
                   UUID categoryId,UUID offeringId,UUID requestId,UUID quoteId,String serviceTitle,long priceCentavos,
                   String currency,UUID areaId,Instant startAt,Instant endAt,Instant expiresAt,boolean holdFlag,long version,
                   List<Action> allowedActions) {}
    @JsonInclude(NON_NULL)
    record History(String fromStatus,String toStatus,Instant occurredAt,String reason) {}
    @JsonInclude(NON_NULL)
    record Detail(@JsonUnwrapped Summary summary,String scope,Address address,String note,List<History> history) {}
    record Terms(UUID provider,String name,UUID category,UUID offering,UUID request,UUID quote,String title,String scope,
                 long price,UUID area,String address,Instant start,Instant end,String notes) {}
    private record Row(Summary summary,UUID customer,String scope,String address,String note) {}

    private final JdbcTemplate db;
    private final BookingPolicy policy;
    private final Calendars calendars;
    private final Offerings offerings;
    private final ProviderCatalog providers;
    private final Access access;
    private final ServiceAddresses addresses;
    private final Transitions transitions;
    private final JsonMapper json;
    private final BookingReviews reviews;

    Bookings(JdbcTemplate db,BookingPolicy policy,Calendars calendars,Offerings offerings,ProviderCatalog providers,
               ServiceAddresses addresses,Transitions transitions,JsonMapper json,BookingReviews reviews,Access access) {
           this.access=access;
        this.db=db; this.policy=policy; this.calendars=calendars; this.offerings=offerings; this.providers=providers;
        this.addresses=addresses; this.transitions=transitions; this.json=json;
        this.reviews=reviews;
    }

    private Summary summary(ResultSet r,boolean customer,boolean approved,Instant now) throws SQLException {
        Instant expiry=r.getTimestamp("expires_at")==null?null:r.getTimestamp("expires_at").toInstant();
        Status status=Status.valueOf(r.getString("status"));
        if (expiry!=null && !now.isBefore(expiry)) status=Status.EXPIRED;
        UUID id=r.getObject("id",UUID.class),provider=r.getObject("provider_id",UUID.class),offering=r.getObject("offering_id",UUID.class);
        UUID category=r.getObject("category_id",UUID.class),area=r.getObject("area_id",UUID.class);
        Instant start=r.getTimestamp("start_at").toInstant(),end=r.getTimestamp("end_at").toInstant();
        if (approved && !customer && status==Status.PENDING && !now.equals(Instant.MIN)) {
            approved=offerings.bookable(offering,provider,category,area,Offerings.PriceMode.FIXED)
                    && calendars.available(provider,start,end);
        }
        boolean hold=r.getBoolean("hold_flag");
        List<Action> actions=switch (status) {
            case PENDING -> customer ? List.of(Action.CANCEL)
                    : approved ? List.of(Action.ACCEPT,Action.DECLINE) : List.of(Action.DECLINE);
                case CONFIRMED -> hold ? List.of() : !customer && (now.equals(Instant.MIN) || !now.isBefore(start))
                    ? List.of(Action.CANCEL,Action.START) : List.of(Action.CANCEL);
                case IN_PROGRESS -> hold || customer ? List.of() : List.of(Action.REQUEST_COMPLETION);
                case COMPLETION_REQUESTED -> hold || !customer ? List.of() : List.of(Action.CONFIRM_COMPLETION);
                case COMPLETED -> customer && !hold && !reviews.submitted(id) ? List.of(Action.REVIEW) : List.of();
            default -> List.of();
        };
        return new Summary(id,status,r.getString("initiated_via"),provider,
            r.getString("provider_name"),r.getString("customer_display_name"),category,
            offering,r.getObject("request_id",UUID.class),r.getObject("quote_id",UUID.class),
                r.getString("service_title_snapshot"),r.getLong("price_centavos"),"PHP",r.getObject("area_id",UUID.class),
            start,end,status==Status.PENDING?expiry:null,
                hold,r.getLong("version"),actions);
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Page<Summary> list(Actor actor,boolean customer,Status filter,String cursor,int limit) {
        var provider=customer?null:providers.owner(actor.id(),false);
        var now=policy.now();
        String owner=customer?"customer_user_id":"provider_id";
        String query="""
                SELECT id,created_at,status,initiated_via,provider_id,provider_name,customer_display_name,category_id,
                       offering_id,request_id,quote_id,service_title_snapshot,price_centavos,area_id,start_at,end_at,
                       expires_at,hold_flag,version FROM booking.bookings WHERE %s=?
                  AND (?::text IS NULL OR CASE WHEN status='PENDING' AND expires_at<=? THEN 'EXPIRED' ELSE status END=?)
                """.formatted(owner);
        String state=filter==null?null:filter.name();
        return Page.query(db,query,(r,n) -> summary(r,customer,!customer && provider.eligible(),now),
                cursor,limit,customer?actor.id():provider.id(),state,from(now),state);
    }

    private Row get(Actor actor,UUID id,boolean lock) {
        return db.query("SELECT * FROM booking.bookings WHERE id=?"+(lock?" FOR UPDATE":""),(r,n) -> {
            UUID owner=r.getObject("customer_user_id",UUID.class);
            boolean customer=actor.id().equals(owner) && actor.roles().contains("CUSTOMER");
            boolean approved=false;
            if (!customer) {
                if (!actor.roles().contains("PROVIDER")) throw missing();
                var provider=providers.owner(actor.id(),false);
                if (!provider.id().equals(r.getObject("provider_id",UUID.class))) throw missing();
                approved=provider.eligible();
            }
            // Commands need the persisted state to materialize an overdue transition.
            var s=summary(r,customer,approved,lock?Instant.MIN:policy.now());
            boolean disclose=customer || switch (s.status()) {
                case CONFIRMED, IN_PROGRESS, COMPLETION_REQUESTED, COMPLETED -> true;
                default -> false;
            };
            return new Row(s,owner,r.getString("scope_snapshot"),disclose?r.getString("address_snapshot_json"):null,
                    disclose?r.getString("note"):null);
        },id).stream().findFirst().orElseThrow(Failure::missing);
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Detail detail(Actor actor,UUID id) {
        var row=get(actor,id,false);
        var history=db.query("""
                SELECT from_status,to_status,occurred_at,reason FROM booking.booking_history
                WHERE booking_id=? ORDER BY version
                """,(r,n) -> new History(r.getString(1),r.getString(2),r.getTimestamp(3).toInstant(),r.getString(4)),id);
        return new Detail(row.summary(),row.scope(),row.address()==null?null:json.readValue(row.address(),Address.class),
                row.note(),history);
    }

    UUID direct(Actor actor,Create body) {
        var offer=offerings.lockPublished(body.offeringId());
        UUID provider=offer.provider().id();
        UUID owner=providers.account(provider,false);
        if (owner.equals(actor.id())) throw forbidden();
        access.lockActiveForWork(owner);
        version(body.offerVersion(),offer.version());
        check(offer.priceMode()==Offerings.PriceMode.FIXED);
        var address=addresses.snapshot(actor.id(),body.addressId());
        check(offer.areaIds().contains(address.areaId()));
        Instant start=utc(body.startAt()), end=start.plusSeconds(offer.durationMinutes()*60L);
        calendars.lock(provider);
        calendars.requireSlot(provider,start,end,true);
        return create(actor,new Terms(provider,offer.provider().publicName(),offer.categoryId(),offer.id(),null,null,
                offer.title(),offer.description(),offer.fixedPriceCentavos(),address.areaId(),json.writeValueAsString(address),
                start,end,optional(body.notes(),2000)),policy.now());
    }

    UUID create(Actor actor,Terms t,Instant now) {
        boolean direct=t.quote()==null;
        String status=direct?"PENDING":"CONFIRMED";
        UUID id=db.queryForObject("""
                INSERT INTO booking.bookings(customer_user_id,customer_display_name,provider_id,provider_name,
                    category_id,offering_id,request_id,quote_id,service_title_snapshot,scope_snapshot,price_centavos,
                    area_id,address_snapshot_json,start_at,end_at,note,status,initiated_via,expires_at)
                VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?::jsonb,?,?,?,?,?,?) RETURNING id
                """,UUID.class,actor.id(),actor.displayName(),t.provider(),t.name(),t.category(),t.offering(),t.request(),
                t.quote(),t.title(),t.scope(),t.price(),t.area(),t.address(),from(t.start()),from(t.end()),t.notes(),status,
                direct?"DIRECT":"QUOTE",direct?from(expires(now,policy.pendingTtl,t.start())):null);
        if (!direct) reserve(id);
        transitions.booking(id,null,status,0,actor.id(),null,now);
        return id;
    }

    private void reserve(UUID id) {
        db.update("""
                INSERT INTO booking.reservations(booking_id,provider_id,start_at,end_at)
                SELECT id,provider_id,start_at,end_at FROM booking.bookings WHERE id=?
                """,id);
    }

    private void live(Summary s) {
        if (s.expiresAt()!=null && !policy.now().isBefore(s.expiresAt()))
            throw new Deadlines.Due(s.id(),true,"INVALID_TRANSITION");
    }

    UUID change(Actor actor,UUID id,Action action,Long expected,String reason) {
        var row=get(actor,id,true);
        var s=row.summary();
        boolean customer=row.customer().equals(actor.id());
        boolean permitted=switch (action) {
            case ACCEPT, DECLINE, START, REQUEST_COMPLETION -> !customer;
            case CONFIRM_COMPLETION -> customer;
            case CANCEL -> customer || s.status()!=Status.PENDING;
            case REVIEW -> false;
        };
        if (!permitted) throw forbidden();
        live(s);
        version(expected,s.version());
        if (!s.allowedActions().contains(action)) throw conflict();
        String next=switch (action) {
            case ACCEPT -> {
                var offer=offerings.lockPublished(s.offeringId());
                if (!offer.provider().id().equals(s.providerId()) || !offer.categoryId().equals(s.categoryId())
                        || offer.priceMode()!=Offerings.PriceMode.FIXED || !offer.areaIds().contains(s.areaId())) throw conflict();
                calendars.lock(s.providerId());
                live(s);
                calendars.requireSlot(s.providerId(),s.startAt(),s.endAt(),false);
                reserve(id);
                yield "CONFIRMED";
            }
            case CANCEL -> {
                if (s.status()==Status.CONFIRMED) release(s);
                yield "CANCELLED";
            }
            case DECLINE -> "DECLINED";
            case START -> {
                if (policy.now().isBefore(s.startAt())) throw conflict();
                yield "IN_PROGRESS";
            }
            case REQUEST_COMPLETION -> "COMPLETION_REQUESTED";
            case REVIEW -> throw conflict();
            case CONFIRM_COMPLETION -> {
                release(s);
                yield "COMPLETED";
            }
        };
        live(s);
        transitions.booking(id,s.status().name(),next,s.version()+1,actor.id(),
                switch (action) {
                    case CANCEL, DECLINE, REQUEST_COMPLETION -> text(reason,500);
                    default -> null;
                },policy.now());
        return id;
    }

    private void release(Summary booking) {
        calendars.lock(booking.providerId());
        if (db.update("UPDATE booking.reservations SET active=false WHERE booking_id=? AND active",booking.id())!=1)
            throw conflict();
    }
}
