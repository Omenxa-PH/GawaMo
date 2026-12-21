package com.omnexa.gawamo.payments.internal;

import java.util.UUID;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import com.omnexa.gawamo.booking.api.CashBookings;
import com.omnexa.gawamo.shared.web.Failure;
import static com.omnexa.gawamo.booking.api.CashBookings.Status.*;
import static org.assertj.core.api.Assertions.*;

public final class CashCommandFixture {
    public static void verify(ApplicationContext context, UUID booking, UUID customer, UUID provider, UUID outsider) {
        var db=context.getBean(JdbcTemplate.class);
        var tx=context.getBean(TransactionTemplate.class);
        var lookup=context.getBean(CashBookings.class);
        var current=new CashRecords(db,lookup);
        var completionRequested=withStatus(db,lookup,COMPLETION_REQUESTED);
        var completed=withStatus(db,lookup,COMPLETED);

        rejects("INVALID_TRANSITION",() -> tx.execute(scope -> current.report(provider,booking,0,12345)));
        rejects("FORBIDDEN",() -> tx.execute(scope -> completionRequested.report(customer,booking,0,12345)));
        rejects("NOT_FOUND",() -> tx.execute(scope -> completionRequested.report(outsider,booking,0,12345)));
        rejects("CASH_AMOUNT_MISMATCH",() -> tx.execute(scope -> completionRequested.report(provider,booking,0,12344)));
        rejects("INVALID_TRANSITION",() -> tx.execute(scope -> completed.confirm(customer,booking,0)));
        assertThat(db.queryForObject("SELECT count(*) FROM payments.cash_records WHERE booking_id=?",Integer.class,booking)).isZero();
        changeHold(db,booking,true);
        rejects("INVALID_TRANSITION",() -> tx.execute(scope -> completionRequested.report(provider,booking,0,12345)));
        changeHold(db,booking,false);
        var reported=tx.execute(scope -> completionRequested.report(provider,booking,0,12345));
        assertThat(reported.status()).isEqualTo(CashRecords.Status.CASH_REPORTED);
        assertThat(reported.reportedCentavos()).isEqualTo(12345L);
        assertThat(reported.version()).isEqualTo(1);
        rejects("INVALID_TRANSITION",() -> tx.execute(scope -> completionRequested.confirm(customer,booking,1)));
        rejects("FORBIDDEN",() -> tx.execute(scope -> completed.confirm(provider,booking,1)));
        rejects("STALE_VERSION",() -> tx.execute(scope -> completed.confirm(customer,booking,0)));
        changeHold(db,booking,true);
        rejects("INVALID_TRANSITION",() -> tx.execute(scope -> completed.confirm(customer,booking,1)));
        changeHold(db,booking,false);
        var badPrice=new CashRecords(db,(id,lock) -> lookup.snapshot(id,lock).map(snapshot -> new CashBookings.Snapshot(
                snapshot.customer(),snapshot.provider(),COMPLETED,snapshot.held(),12346,snapshot.currency(),true)));
        rejects("INVALID_TRANSITION",() -> tx.execute(scope -> badPrice.confirm(customer,booking,1)));
        assertThat(tx.execute(scope -> completed.confirm(customer,booking,1)).status()).isEqualTo(CashRecords.Status.CASH_CONFIRMED);

        assertThatThrownBy(() -> tx.execute(scope -> completed.dispute(customer,booking,2,UUID::randomUUID)))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> tx.execute(scope -> completed.dispute(customer,booking,2,() -> {
            changeHold(db,booking,true);
            throw new IllegalStateException("Synthetic case failure");
        }))).isInstanceOf(IllegalStateException.class);
        assertThat(db.queryForObject("SELECT hold_flag FROM booking.bookings WHERE id=?",Boolean.class,booking)).isFalse();
        var dispute=UUID.randomUUID();
        var opened=tx.execute(scope -> completed.dispute(provider,booking,2,() -> {
            changeHold(db,booking,true);
            return dispute;
        }));
        assertThat(opened).isEqualTo(dispute);
        assertThat(db.queryForObject("SELECT hold_flag FROM booking.bookings WHERE id=?",Boolean.class,booking)).isTrue();
        assertThat(db.queryForList("SELECT status FROM payments.cash_history WHERE booking_id=? ORDER BY version",String.class,booking))
                .containsExactly("CASH_DUE","CASH_REPORTED","CASH_CONFIRMED","CASH_DISPUTED");
        assertThat(db.queryForObject("SELECT confirmed_by FROM payments.cash_records WHERE booking_id=?",UUID.class,booking))
                .isEqualTo(customer);
    }

    private static CashRecords withStatus(JdbcTemplate db, CashBookings bookings, CashBookings.Status status) {
        return new CashRecords(db,(id,lock) -> bookings.snapshot(id,lock).map(snapshot -> new CashBookings.Snapshot(
                snapshot.customer(),snapshot.provider(),status,snapshot.held(),snapshot.priceCentavos(),snapshot.currency(),true)));
    }

    private static void changeHold(JdbcTemplate db, UUID booking, boolean held) {
        db.update("UPDATE booking.bookings SET hold_flag=? WHERE id=?",held,booking);
    }

    private static void rejects(String code, Runnable command) {
        assertThatThrownBy(command::run).isInstanceOfSatisfying(Failure.class,failure -> assertThat(failure.code).isEqualTo(code));
    }
}