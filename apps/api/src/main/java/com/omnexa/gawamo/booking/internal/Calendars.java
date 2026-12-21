package com.omnexa.gawamo.booking.internal;

import java.sql.Timestamp;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import tools.jackson.databind.json.JsonMapper;
import com.omnexa.gawamo.catalog.api.Offerings;
import com.omnexa.gawamo.providers.api.ProviderCatalog;
import static com.omnexa.gawamo.booking.internal.BookingPolicy.*;
import static com.omnexa.gawamo.shared.web.Failure.*;

@Service
class Calendars {
    record Interval(String startLocal,String endLocal) {}
    record Weekly(Integer dayOfWeek,String startLocal,String endLocal) {}
    record Replacement(LocalDate localDate,Boolean closed,List<Interval> intervals) {}
    record Edit(Long expectedVersion,List<Weekly> weekly,List<Replacement> overrides) {}
    record Schedule(long version,List<Weekly> weekly,List<Replacement> overrides) {}
    record Slot(Instant startAt,Instant endAt) {}
    record Slots(String timeZone,List<Slot> items) {}
    private static final DateTimeFormatter HM=DateTimeFormatter.ofPattern("HH:mm");
    private final JdbcTemplate db;
    private final JsonMapper json;
    private final Offerings offerings;
    private final ProviderCatalog providers;
    private final BookingPolicy policy;

    Calendars(JdbcTemplate db,JsonMapper json,Offerings offerings,ProviderCatalog providers,BookingPolicy policy) {
        this.db=db;
        this.json=json;
        this.offerings=offerings;
        this.providers=providers;
        this.policy=policy;
    }

    // Insert on first mutation only. Every writer holds this row until commit.
    long lock(UUID provider) {
        db.update("INSERT INTO booking.calendars(provider_id) VALUES(?) ON CONFLICT(provider_id) DO NOTHING",provider);
        return db.queryForObject("SELECT version FROM booking.calendars WHERE provider_id=? FOR UPDATE",Long.class,provider);
    }

    private UUID eligible(UUID user,boolean lock) {
        var owner=providers.owner(user,lock);
        if (!owner.eligible()) throw forbidden();
        return owner.id();
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Schedule own(UUID user) { return read(eligible(user,false)); }

    private Schedule read(UUID provider) {
        long version=db.queryForObject("SELECT coalesce((SELECT version FROM booking.calendars WHERE provider_id=?),0)",
                Long.class,provider);
        var weekly=db.query("""
                SELECT * FROM booking.weekly_availability WHERE provider_id=? ORDER BY day_of_week,start_local
                """,(r,n) -> new Weekly(r.getInt("day_of_week"),r.getObject("start_local",LocalTime.class).format(HM),
                r.getObject("end_local",LocalTime.class).format(HM)),provider);
        var overrides=db.query("""
                SELECT * FROM booking.availability_overrides WHERE provider_id=? ORDER BY local_date
                """,(r,n) -> new Replacement(r.getObject("local_date",LocalDate.class),r.getBoolean("closed"),
                List.of(json.readValue(r.getString("intervals_json"),Interval[].class))),provider);
        return new Schedule(version,weekly,overrides);
    }

    private static LocalTime time(String value) {
        check(value!=null && value.matches("([01][0-9]|2[0-3]):[0-5][0-9]"));
        return LocalTime.parse(value);
    }

    private static void validate(List<Interval> intervals) {
        LocalTime previous=LocalTime.MIN;
        for (var span:intervals) {
            check(span!=null);
            var start=time(span.startLocal());
            var end=time(span.endLocal());
            check(start.isBefore(end) && !start.isBefore(previous));
            previous=end;
        }
    }

    static List<Interval> hours(Schedule s,LocalDate date) {
        for (var day:s.overrides()) if (date.equals(day.localDate())) return day.intervals();
        return s.weekly().stream().filter(w -> w.dayOfWeek()==date.getDayOfWeek().getValue())
                .map(w -> new Interval(w.startLocal(),w.endLocal())).toList();
    }

    static boolean fits(Schedule s,Instant start,Instant end) {
        if (!validInterval(start,end)) return false;
        var local=start.atZone(MANILA);
        var finish=end.atZone(MANILA).toLocalTime();
        return hours(s,local.toLocalDate()).stream().anyMatch(span ->
                !local.toLocalTime().isBefore(time(span.startLocal())) && !finish.isAfter(time(span.endLocal())));
    }

    @Transactional
    public Schedule replace(UUID user,Edit edit) {
        UUID provider=eligible(user,true);
        long current=lock(provider);
        version(edit.expectedVersion(),current);
        check(edit.weekly()!=null && edit.overrides()!=null);
        var candidate=new Schedule(current+1,edit.weekly(),edit.overrides());
        Map<Integer,List<Interval>> groups=new HashMap<>();
        for (var w:edit.weekly()) {
            check(w!=null && w.dayOfWeek()!=null && w.dayOfWeek()>=1 && w.dayOfWeek()<=7);
            groups.computeIfAbsent(w.dayOfWeek(),k -> new ArrayList<>()).add(new Interval(w.startLocal(),w.endLocal()));
        }
        groups.values().forEach(Calendars::validate);
        Set<LocalDate> dates=new HashSet<>();
        for (var d:edit.overrides()) {
            check(d!=null && d.localDate()!=null && dates.add(d.localDate()) && d.closed()!=null
                    && d.intervals()!=null && d.closed()==d.intervals().isEmpty());
            validate(d.intervals());
        }
        for (var slot:db.query("SELECT start_at,end_at FROM booking.reservations WHERE provider_id=? AND active",
                (r,n) -> new Slot(r.getTimestamp(1).toInstant(),r.getTimestamp(2).toInstant()),provider)) {
            if (!fits(candidate,slot.startAt(),slot.endAt())) throw unavailableSlot();
        }
        db.update("DELETE FROM booking.weekly_availability WHERE provider_id=?",provider);
        db.update("DELETE FROM booking.availability_overrides WHERE provider_id=?",provider);
        for (var w:edit.weekly()) db.update("""
                INSERT INTO booking.weekly_availability(provider_id,day_of_week,start_local,end_local) VALUES(?,?,?,?)
                """,provider,w.dayOfWeek(),time(w.startLocal()),time(w.endLocal()));
        for (var d:edit.overrides()) db.update("""
                INSERT INTO booking.availability_overrides(provider_id,local_date,closed,intervals_json) VALUES(?,?,?,?::jsonb)
                """,provider,d.localDate(),d.closed(),json.writeValueAsString(d.intervals()));
        db.update("UPDATE booking.calendars SET version=version+1,updated_at=now() WHERE provider_id=?",provider);
        return read(provider);
    }

    boolean available(UUID provider,Instant start,Instant end) {
        return fits(read(provider),start,end) && !db.queryForObject("""
                SELECT EXISTS(SELECT FROM booking.reservations WHERE provider_id=? AND active
                  AND tstzrange(start_at,end_at,'[)') && tstzrange(?,?,'[)'))
                """,Boolean.class,provider,Timestamp.from(start),Timestamp.from(end));
    }

    void requireSlot(UUID provider,Instant start,Instant end,boolean submission) {
        Instant now=policy.now();
        check(validInterval(start,end));
        if (!now.isBefore(start) || submission && !policy.inWindow(now,start) || !available(provider,start,end))
            throw unavailableSlot();
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Slots slots(UUID id,LocalDate from,LocalDate to) {
        check(from.getYear()>=1 && to.getYear()<=9999 && !to.isBefore(from) && to.isBefore(from.plusDays(7)));
        var offering=offerings.detail(id);
        check(offering.priceMode()==Offerings.PriceMode.FIXED);
        UUID provider=offering.provider().id();
        Schedule schedule=read(provider);
        Instant now=policy.now();
        var busy=db.query("""
                SELECT start_at,end_at FROM booking.reservations WHERE provider_id=? AND active
                  AND tstzrange(start_at,end_at,'[)') && tstzrange(?,?,'[)')
                """,(r,n) -> new Slot(r.getTimestamp(1).toInstant(),r.getTimestamp(2).toInstant()),provider,
                Timestamp.from(from.atStartOfDay(MANILA).toInstant()),Timestamp.from(to.plusDays(1).atStartOfDay(MANILA).toInstant()));
        List<Slot> items=new ArrayList<>();
        for (var day=from;!day.isAfter(to);day=day.plusDays(1)) {
            Instant midnight=day.atStartOfDay(MANILA).toInstant();
            for (int minute=0;minute<1440;minute+=30) {
                Instant start=midnight.plusSeconds(minute*60L);
                Instant end=start.plusSeconds(offering.durationMinutes()*60L);
                if (policy.inWindow(now,start) && fits(schedule,start,end)
                        && busy.stream().noneMatch(b -> b.startAt().isBefore(end) && start.isBefore(b.endAt())))
                    items.add(new Slot(start,end));
            }
        }
        return new Slots(MANILA.getId(),items);
    }
}
