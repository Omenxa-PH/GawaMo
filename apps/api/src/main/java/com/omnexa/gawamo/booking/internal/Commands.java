package com.omnexa.gawamo.booking.internal;

import java.sql.SQLException;
import java.util.UUID;
import java.util.function.*;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import com.omnexa.gawamo.shared.Idempotency;
import com.omnexa.gawamo.shared.web.Failure;

@Component
final class Commands {
    private final TransactionTemplate tx;
    private final Idempotency keys;
    private final Deadlines deadlines;

    Commands(TransactionTemplate tx,Idempotency keys,Deadlines deadlines) {
        this.tx=tx; this.keys=keys; this.deadlines=deadlines;
    }

    <T> T run(UUID actor,String scope,UUID key,Object body,int status,Supplier<UUID> write,Function<UUID,T> read) {
        try {
            return tx.execute(ignored -> read.apply(keys.once(actor,scope,key,body,status,write)));
        } catch (Deadlines.Due expired) {
            // The rejected command and key rolled back. Re-lock and commit only actual expiry.
            deadlines.expire(expired.id,expired.direct);
            throw new Failure(409,expired.getMessage());
        } catch (DataAccessException e) {
            if (e.getMostSpecificCause() instanceof SQLException sql && "23P01".equals(sql.getSQLState()))
                throw BookingPolicy.unavailableSlot();
            throw e;
        }
    }
}
