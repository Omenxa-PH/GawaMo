package com.omnexa.gawamo.payments.internal;

import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import com.omnexa.gawamo.identity.api.Access;
import com.omnexa.gawamo.shared.Idempotency;
import com.omnexa.gawamo.shared.web.Failure;

@RestController
class CashController {
    record Report(Long expectedVersion, Long reportedCentavos) {}
    record Confirm(Long expectedVersion) {}

    private final Access access;
    private final CashRecords cash;
    private final Idempotency keys;
    private final TransactionTemplate tx;

    CashController(Access access, CashRecords cash, Idempotency keys, TransactionTemplate tx) {
        this.access=access; this.cash=cash; this.keys=keys; this.tx=tx;
    }

    @GetMapping("/api/v1/bookings/{id}/cash")
    CashRecords.View read(@PathVariable UUID id) { return cash.read(access.verified().id(),id); }

    @PostMapping("/api/v1/bookings/{id}/cash/report")
    CashRecords.View report(@PathVariable UUID id,@RequestHeader("Idempotency-Key") UUID key,@RequestBody Report body) {
        UUID actor=access.verified().id();
        Failure.check(body.expectedVersion()!=null && body.expectedVersion()>=0 && body.reportedCentavos()!=null
                && body.reportedCentavos()>0);
        return command(actor,id,"report",key,body,() -> cash.report(actor,id,body.expectedVersion(),body.reportedCentavos()));
    }

    @PostMapping("/api/v1/bookings/{id}/cash/confirm")
    CashRecords.View confirm(@PathVariable UUID id,@RequestHeader("Idempotency-Key") UUID key,@RequestBody Confirm body) {
        UUID actor=access.verified().id();
        Failure.check(body.expectedVersion()!=null && body.expectedVersion()>=0);
        return command(actor,id,"confirm",key,body,() -> cash.confirm(actor,id,body.expectedVersion()));
    }

    private CashRecords.View command(UUID actor,UUID booking,String action,UUID key,Object body,Supplier<CashRecords.View> mutation) {
        return tx.execute(ignored -> cash.read(actor,keys.once(actor,"bookings/"+booking+"/cash/"+action,key,body,200,
                () -> mutation.get().bookingId())));
    }
}