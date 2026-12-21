package com.omnexa.gawamo.booking.internal;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import com.omnexa.gawamo.booking.api.CashBookings;
import com.omnexa.gawamo.providers.api.ProviderCatalog;

@Service
class CashBookingLookup implements CashBookings {
    private final JdbcTemplate db;
    private final ProviderCatalog providers;

    CashBookingLookup(JdbcTemplate db, ProviderCatalog providers) { this.db=db; this.providers=providers; }

    @Transactional(propagation=Propagation.MANDATORY)
    public Optional<Snapshot> snapshot(UUID booking, boolean lock) {
        return db.query("""
                SELECT customer_user_id,provider_id,status,hold_flag,price_centavos,currency,
                    EXISTS (SELECT 1 FROM booking.booking_history WHERE booking_id=bookings.id AND to_status='CONFIRMED')
                        AS previously_confirmed
                FROM booking.bookings WHERE id=?
                """+(lock?" FOR UPDATE":""),(row,index) -> new Snapshot(row.getObject("customer_user_id",UUID.class),
                providers.account(row.getObject("provider_id",UUID.class),false),Status.valueOf(row.getString("status")),
                row.getBoolean("hold_flag"),row.getLong("price_centavos"),row.getString("currency"),
                row.getBoolean("previously_confirmed")),booking).stream().findFirst();
    }
}