package com.omnexa.gawamo.booking.internal;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import com.omnexa.gawamo.booking.api.CommunicationBookings;
import com.omnexa.gawamo.providers.api.ProviderCatalog;

@Service
class CommunicationLookup implements CommunicationBookings {
    private final JdbcTemplate db;
    private final ProviderCatalog providers;
    private final Clock clock;

    CommunicationLookup(JdbcTemplate db, ProviderCatalog providers, Clock clock) {
        this.db=db; this.providers=providers; this.clock=clock;
    }

    @Override public Optional<Parties> booking(UUID booking, boolean lock) {
        return db.query("SELECT customer_user_id,provider_id,request_id,status,expires_at,hold_flag "
                        +"FROM booking.bookings WHERE id=?"+(lock?" FOR SHARE":""), (row,index) -> {
            UUID provider=row.getObject("provider_id",UUID.class);
            UUID account=providers.account(provider,false);
            String status=row.getString("status");
            boolean writable=switch (status) {
                case "PENDING" -> future(row.getTimestamp("expires_at"));
                case "CONFIRMED", "IN_PROGRESS", "COMPLETION_REQUESTED" -> true;
                case "COMPLETED" -> row.getBoolean("hold_flag");
                default -> false;
            };
            return new Parties(row.getObject("customer_user_id",UUID.class),provider,account,writable,
                    row.getObject("request_id",UUID.class));
        },booking).stream().findFirst();
    }

    @Override public Optional<Parties> request(UUID request, UUID provider, boolean lock) {
        return db.query("""
                SELECT customer_user_id,status,expires_at FROM booking.job_requests
                WHERE id=? AND EXISTS (SELECT 1 FROM booking.quotes WHERE request_id=? AND provider_id=?)
                """+(lock?" FOR SHARE":""), (row,index) -> {
            boolean writable="OPEN".equals(row.getString("status")) && future(row.getTimestamp("expires_at"))
                    && Boolean.TRUE.equals(db.queryForObject("""
                    SELECT EXISTS(SELECT 1 FROM booking.quotes
                    WHERE request_id=? AND provider_id=? AND status='SUBMITTED' AND expires_at>?)
                    """,Boolean.class,request,provider,Timestamp.from(clock.instant())));
            return new Parties(row.getObject("customer_user_id",UUID.class),provider,providers.account(provider,false),
                    writable,null);
        },request,request,provider).stream().findFirst();
    }

    @Override public Optional<QuoteNotice> quote(UUID quote) {
        return db.query("""
                SELECT quotes.request_id,quotes.provider_id,requests.customer_user_id
                FROM booking.quotes quotes JOIN booking.job_requests requests ON requests.id=quotes.request_id WHERE quotes.id=?
                """,(row,index) -> new QuoteNotice(row.getObject("request_id",UUID.class),
                        row.getObject("customer_user_id",UUID.class),providers.account(row.getObject("provider_id",UUID.class),false)),
                quote).stream().findFirst();
    }

    @Override public Optional<UUID> requestOwner(UUID request) {
        return db.queryForList("SELECT customer_user_id FROM booking.job_requests WHERE id=?",UUID.class,request).stream().findFirst();
    }

    private boolean future(Timestamp value) { return value!=null && clock.instant().isBefore(value.toInstant()); }
}