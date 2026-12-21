package com.omnexa.gawamo.messaging.internal;

import java.util.UUID;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import com.omnexa.gawamo.payments.api.CashReconciliation;

@Service
public class CashEventWorker {
    private record Event(UUID id, UUID booking) {}
    private final JdbcTemplate db;
    private final TransactionTemplate tx;
    private final CashReconciliation cash;
    private final boolean enabled;

    CashEventWorker(JdbcTemplate db, TransactionTemplate tx, CashReconciliation cash,
                    @Value("${app.cash.worker-enabled:true}") boolean enabled) {
        this.db=db; this.tx=tx; this.cash=cash; this.enabled=enabled;
    }

    @Scheduled(fixedDelay=2000,initialDelay=2000)
    void scheduled() { if (enabled) deliver(); }

    public void deliver() {
        var events=db.query("""
                SELECT id,aggregate_id FROM messaging.outbox
                WHERE cash_applied_at IS NULL AND event_type IN ('BookingConfirmed','BookingCancelled')
                    AND coalesce(cash_retry_at,created_at)<=statement_timestamp()
                ORDER BY coalesce(cash_retry_at,created_at),id LIMIT 16
                """,(row,index) -> new Event(row.getObject("id",UUID.class),row.getObject("aggregate_id",UUID.class)));
        for (var event:events) {
            try {
                tx.executeWithoutResult(ignored -> {
                    cash.reconcile(event.booking());
                    db.update("""
                            UPDATE messaging.outbox SET cash_applied_at=statement_timestamp(),cash_retry_at=null
                            WHERE id=? AND cash_applied_at IS NULL
                            """,event.id());
                });
            } catch (RuntimeException failure) {
                LoggerFactory.getLogger(CashEventWorker.class).warn("Cash reconciliation deferred for outbox row {}",event.id());
                db.update("""
                        UPDATE messaging.outbox SET cash_retry_at=statement_timestamp()+interval '30 seconds'
                        WHERE id=? AND cash_applied_at IS NULL
                        """,event.id());
            }
        }
    }
}