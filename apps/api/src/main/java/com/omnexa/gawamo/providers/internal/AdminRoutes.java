package com.omnexa.gawamo.providers.internal;

import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import com.omnexa.gawamo.identity.api.Access;
import com.omnexa.gawamo.providers.internal.Applications.*;
import com.omnexa.gawamo.providers.internal.Profiles.OwnerProvider;
import com.omnexa.gawamo.shared.*;
import com.omnexa.gawamo.shared.web.Page;

@RestController
@Transactional
@RequestMapping("/api/v1/admin")
class AdminRoutes {
    record Action(Long expectedVersion,String reason) {}
    private final Access access;
    private final Applications applications;
    private final Profiles profiles;
    private final Idempotency keys;
    private final Audit audit;

    AdminRoutes(Access access,Applications applications,Profiles profiles,Idempotency keys,Audit audit) {
        this.access=access;
        this.applications=applications;
        this.profiles=profiles;
        this.keys=keys;
        this.audit=audit;
    }

    @GetMapping("/verifications")
    public Page<Summary> queue(@RequestParam(required=false) String status,@RequestParam(required=false) String cursor,
                               @RequestParam(defaultValue="20") int limit) {
        access.require("ADMIN_VERIFIER");
        return applications.queue(status,cursor,limit);
    }

    @GetMapping("/verifications/{id}")
    public Application review(@PathVariable UUID id) {
        UUID actor=access.require("ADMIN_VERIFIER").id();
        var application=applications.detail(applications.find(id,null,false));
        audit.record(actor,"APPLICATION_READ","APPLICATION",id,null);
        return application;
    }

    @PostMapping("/verifications/{id}/approve")
    public Application approve(@PathVariable UUID id,@RequestBody Decision input,@RequestHeader("Idempotency-Key") UUID key) {
        return decide(id,input,key,true);
    }

    @PostMapping("/verifications/{id}/reject")
    public Application reject(@PathVariable UUID id,@RequestBody Decision input,@RequestHeader("Idempotency-Key") UUID key) {
        return decide(id,input,key,false);
    }

    private Application decide(UUID id,Decision input,UUID key,boolean approve) {
        UUID actor=access.require("ADMIN_VERIFIER").id();
        UUID result=keys.once(actor,(approve?"approve:":"reject:")+id,key,input,200,
                () -> applications.decide(actor,id,input,approve));
        return applications.detail(applications.find(result,null,false));
    }

    @GetMapping("/providers")
    public Page<OwnerProvider> providers(@RequestParam(required=false) String status,@RequestParam(required=false) String cursor,
                                         @RequestParam(defaultValue="20") int limit) {
        access.require("ADMIN_OPS");
        return profiles.list(status,cursor,limit);
    }

    @PostMapping("/providers/{id}/suspend")
    public OwnerProvider suspend(@PathVariable UUID id,@RequestBody Action input,@RequestHeader("Idempotency-Key") UUID key) {
        return state(id,input,key,true);
    }

    @PostMapping("/providers/{id}/reinstate")
    public OwnerProvider reinstate(@PathVariable UUID id,@RequestBody Action input,@RequestHeader("Idempotency-Key") UUID key) {
        return state(id,input,key,false);
    }

    private OwnerProvider state(UUID id,Action input,UUID key,boolean suspend) {
        UUID actor=access.require("ADMIN_OPS").id();
        UUID result=keys.once(actor,(suspend?"suspend:":"reinstate:")+id,key,input,200,
                () -> applications.changeStatus(actor,id,input.expectedVersion(),input.reason(),suspend));
        return profiles.view(profiles.find(result,false));
    }
}
