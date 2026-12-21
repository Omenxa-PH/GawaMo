package com.omnexa.gawamo.identity.internal;

import java.util.*;
import com.omnexa.gawamo.identity.api.ServiceAddresses;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import com.omnexa.gawamo.identity.api.Actor;
import com.omnexa.gawamo.shared.*;
import com.omnexa.gawamo.shared.web.*;
import static com.omnexa.gawamo.shared.web.Failure.*;

@RestController
@RequestMapping("/api/v1/me")
class Account implements ServiceAddresses {
    record ChangeName(String displayName, Long expectedVersion) {}
    record NewAddress(UUID areaId, String label, String line1, String line2, String postalCode) {}
    record EditAddress(UUID areaId, String label, String line1, String line2, String postalCode, Long expectedVersion) {}

    record Privacy(String kind,String description) {}
    record Receipt(UUID id,String status) {}

    private static final RowMapper<Address> ADDRESS = (r,i) -> new Address(r.getObject("id",UUID.class),
            r.getObject("area_id",UUID.class),r.getString("label"),r.getString("line1"),
            r.getString("line2"),r.getString("postal_code"),r.getLong("version"));
    private static final RowMapper<Receipt> RECEIPT = (r,i) -> new Receipt(r.getObject("id",UUID.class),r.getString("status"));
    private final JdbcTemplate db;
    private final Sessions sessions;
    private final AreaLookup areas;
    private final Audit audit;
    private final Idempotency keys;

    Account(JdbcTemplate db,Sessions sessions,AreaLookup areas,Audit audit,Idempotency keys) {
        this.db=db;
        this.sessions=sessions;
        this.areas=areas;
        this.audit=audit;
        this.keys=keys;
    }

    @GetMapping
    public Actor me() { return sessions.signedIn(); }

    @PatchMapping
    @Transactional
    public Actor edit(@RequestBody ChangeName body) {
        Actor actor=sessions.verified();
        version(body.expectedVersion(),actor.version());
        if (db.update("""
                UPDATE identity.users SET display_name=?,version=version+1,updated_at=now() WHERE id=? AND version=?
                """,text(body.displayName(),80),actor.id(),actor.version())!=1) throw new Failure(409,"STALE_VERSION");
        return sessions.actor(actor.id());
    }

    @GetMapping("/addresses")
    Page<Address> addresses(@RequestParam(required=false) String cursor,@RequestParam(defaultValue="20") int limit) {
        return Page.query(db,"SELECT * FROM identity.addresses WHERE user_id=?",ADDRESS,cursor,limit,sessions.require("CUSTOMER").id());
    }

    @PostMapping("/addresses")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Address add(@RequestBody NewAddress body) {
        UUID user=sessions.require("CUSTOMER").id();
        areas.requireActive(body.areaId());
        return db.queryForObject("""
                INSERT INTO identity.addresses(user_id,area_id,label,line1,line2,postal_code) VALUES(?,?,?,?,?,?) RETURNING *
                """,ADDRESS,user,body.areaId(),text(body.label(),80),text(body.line1(),200),
                optional(body.line2(),200),optional(body.postalCode(),16));
    }

    @Override
    public Address snapshot(UUID customer, UUID addressId) {
        check(addressId!=null);
        sessions.lockActiveForWork(customer);
        Address address=db.query("SELECT * FROM identity.addresses WHERE user_id=? AND id=? FOR SHARE",
                ADDRESS,customer,addressId).stream().findFirst().orElseThrow(Failure::missing);
        areas.requireActive(address.areaId());
        return address;
    }

    private UUID owner(UUID id,Long expected) {
        UUID user=sessions.require("CUSTOMER").id();
        var row=db.query("SELECT * FROM identity.addresses WHERE id=? AND user_id=? FOR UPDATE",ADDRESS,id,user)
                .stream().findFirst().orElseThrow(Failure::missing);
        version(expected,row.version());
        return user;
    }

    @PatchMapping("/addresses/{id}")
    @Transactional
    public Address edit(@PathVariable UUID id,@RequestBody EditAddress body) {
        UUID user=owner(id,body.expectedVersion());
        areas.requireActive(body.areaId());
        return db.queryForObject("""
                UPDATE identity.addresses SET area_id=?,label=?,line1=?,line2=?,postal_code=?,updated_at=now(),version=version+1
                WHERE id=? AND user_id=? RETURNING *
                """,ADDRESS,body.areaId(),text(body.label(),80),text(body.line1(),200),optional(body.line2(),200),
                optional(body.postalCode(),16),id,user);
    }

    @DeleteMapping("/addresses/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void remove(@PathVariable UUID id,@RequestParam long expectedVersion) {
        db.update("DELETE FROM identity.addresses WHERE id=? AND user_id=?",id,owner(id,expectedVersion));
    }

    @PostMapping("/privacy-requests")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Receipt request(@RequestBody Privacy body,@RequestHeader("Idempotency-Key") UUID key) {
        UUID user=sessions.verified().id();
        check(body.kind()!=null && Set.of("ACCESS","CORRECTION","DELETION","DEACTIVATION").contains(body.kind()));
        UUID id=keys.once(user,"privacy",key,body,201,() -> {
            UUID created=db.queryForObject("""
                    INSERT INTO identity.privacy_requests(user_id,kind,description) VALUES(?,?,?) RETURNING id
                    """,UUID.class,user,body.kind(),optional(body.description(),2000));
            audit.record(user,"PRIVACY_REQUESTED","PRIVACY_REQUEST",created,null);
            return created;
        });
        return db.queryForObject("SELECT id,status FROM identity.privacy_requests WHERE user_id=? AND id=?",RECEIPT,user,id);
    }

    @GetMapping("/privacy-requests")
    Page<Receipt> requests(@RequestParam(required=false) String cursor,@RequestParam(defaultValue="20") int limit) {
        return Page.query(db,"SELECT id,status,created_at FROM identity.privacy_requests WHERE user_id=?",
                RECEIPT,cursor,limit,sessions.verified().id());
    }
}
