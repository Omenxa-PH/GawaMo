package com.omnexa.gawamo.trust.internal;

import java.util.UUID;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;
import com.omnexa.gawamo.identity.api.Access;
import com.omnexa.gawamo.shared.Idempotency;
import com.omnexa.gawamo.shared.web.Page;
import static org.springframework.http.HttpStatus.CREATED;

@RestController
@RequestMapping("/api/v1")
class DisputeController {
    private final Access access;
    private final Disputes disputes;
    private final Idempotency keys;
    private final TransactionTemplate tx;

    DisputeController(Access access,Disputes disputes,Idempotency keys,TransactionTemplate tx) {
        this.access=access; this.disputes=disputes; this.keys=keys; this.tx=tx;
    }

    @PostMapping("/bookings/{id}/disputes") @ResponseStatus(CREATED)
    Disputes.View open(@PathVariable UUID id,@RequestHeader("Idempotency-Key") UUID key,@RequestBody Disputes.Open input) {
        UUID actor=access.verified().id();
        return tx.execute(ignored -> disputes.receipt(actor,id,keys.once(actor,"bookings/"+id+"/disputes",key,input,201,
                () -> disputes.open(actor,id,input))));
    }

    @PostMapping("/bookings/{id}/cash/dispute") @ResponseStatus(CREATED)
    Disputes.View openCash(@PathVariable UUID id,@RequestHeader("Idempotency-Key") UUID key,@RequestBody Disputes.CashOpen input) {
        UUID actor=access.verified().id();
        return tx.execute(ignored -> disputes.receipt(actor,id,keys.once(actor,"bookings/"+id+"/cash/dispute",key,input,201,
                () -> disputes.openCash(actor,id,input))));
    }

    @GetMapping("/bookings/{id}/disputes")
    Page<Disputes.View> list(@PathVariable UUID id,@RequestParam(required=false) String cursor,@RequestParam(defaultValue="20") int limit) {
        UUID actor=access.verified().id();
        return tx.execute(ignored -> disputes.list(actor,id,cursor,limit));
    }

    @GetMapping("/admin/disputes")
    Page<Disputes.View> queue(@RequestParam(required=false) Disputes.Status status,
                            @RequestParam(required=false) String cursor,@RequestParam(defaultValue="20") int limit) {
        access.require("ADMIN_SUPPORT");
        return disputes.queue(status,cursor,limit);
    }

    @GetMapping("/admin/disputes/{id}")
    Disputes.Detail detail(@PathVariable UUID id) {
        UUID actor=access.require("ADMIN_SUPPORT").id();
        return tx.execute(ignored -> disputes.detail(actor,id));
    }

    @PostMapping("/admin/disputes/{id}/start-review")
    Disputes.View start(@PathVariable UUID id,@RequestBody Disputes.Start input) {
        UUID actor=access.require("ADMIN_SUPPORT").id();
        return tx.execute(ignored -> disputes.start(actor,id,input));
    }

    @PostMapping("/admin/disputes/{id}/resolve")
    Disputes.View resolve(@PathVariable UUID id,@RequestHeader("Idempotency-Key") UUID key,@RequestBody Disputes.Resolve input) {
        UUID actor=access.require("ADMIN_SUPPORT").id();
        return tx.execute(ignored -> disputes.view(keys.once(actor,"admin/disputes/"+id+"/resolve",key,input,200,
                () -> disputes.resolve(actor,id,input)),false));
    }
}