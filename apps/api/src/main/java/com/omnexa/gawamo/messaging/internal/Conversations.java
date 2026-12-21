package com.omnexa.gawamo.messaging.internal;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import com.omnexa.gawamo.booking.api.CommunicationBookings;
import com.omnexa.gawamo.booking.api.CommunicationBookings.Parties;
import com.omnexa.gawamo.identity.api.Actor;
import com.omnexa.gawamo.identity.api.CommunicationAccounts;
import com.omnexa.gawamo.shared.Publication;
import com.omnexa.gawamo.shared.web.Failure;
import com.omnexa.gawamo.shared.web.Page;
import static com.omnexa.gawamo.shared.web.Failure.*;

@Service
class Conversations {
    record Open(UUID bookingId, UUID requestId, UUID providerId) {}
    record Send(String body, UUID clientMessageId) {}
    record Read(UUID lastReadMessageId) {}
    record Block(Boolean blocked) {}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record View(UUID id, UUID bookingId, UUID requestId, UUID providerId, UUID previousConversationId,
                String counterpartyDisplayName, Instant lastMessageAt, long unreadCount, boolean readOnly, boolean blockedByMe) {}
    record Message(UUID id, UUID conversationId, String senderDisplayName, UUID senderId, String body,
                   Instant createdAt, UUID clientMessageId) {}
    record Thread(UUID id, UUID booking, UUID request, UUID provider, UUID customer, UUID providerAccount, Instant latest) {
        UUID other(UUID actor) { return actor.equals(customer)?providerAccount:customer; }
    }
    record Pair(UUID first, UUID second) {
        static Pair of(UUID actor, UUID other) {
            return actor.toString().compareTo(other.toString())<0?new Pair(actor,other):new Pair(other,actor);
        }
    }
    record Blocks(boolean first, boolean second) {
        boolean any() { return first || second; }
        boolean own(Pair pair, UUID actor) { return pair.first.equals(actor)?first:second; }
    }

    private static final RowMapper<Thread> THREAD=(row,index) -> new Thread(row.getObject("id",UUID.class),
            row.getObject("booking_id",UUID.class),row.getObject("request_id",UUID.class),row.getObject("provider_id",UUID.class),
            row.getObject("customer_user_id",UUID.class),row.getObject("provider_user_id",UUID.class),
            row.getTimestamp("last_message_at")==null?null:row.getTimestamp("last_message_at").toInstant());
    private static final RowMapper<Message> MESSAGE=(row,index) -> new Message(row.getObject("id",UUID.class),
            row.getObject("conversation_id",UUID.class),row.getString("sender_display_name"),row.getObject("sender_user_id",UUID.class),
            row.getString("body"),row.getTimestamp("created_at").toInstant(),row.getObject("client_message_id",UUID.class));

    private final JdbcTemplate db;
    private final CommunicationBookings bookings;
    private final CommunicationAccounts accounts;
    private final Publication events;

    Conversations(JdbcTemplate db, CommunicationBookings bookings, CommunicationAccounts accounts, Publication events) {
        this.db=db; this.bookings=bookings; this.accounts=accounts; this.events=events;
    }

    Page<View> list(UUID actor, String cursor, int limit) {
        return Page.query(db,"""
                SELECT id,booking_id,request_id,provider_id,customer_user_id,provider_user_id,last_message_at,
                    coalesce(last_message_at,created_at) AS created_at
                FROM messaging.conversations WHERE customer_user_id=? OR provider_user_id=?
                """,THREAD,cursor,limit,actor,actor).map(thread -> view(actor,thread));
    }

    View detail(UUID actor, UUID id) { return view(actor,own(actor,id,false)); }

    UUID open(UUID actor, Open input) {
        check(input.bookingId==null?(input.requestId!=null && input.providerId!=null)
                :(input.requestId==null && input.providerId==null));
        Parties parties=parties(input.bookingId,input.requestId,input.providerId,false);
        if (!parties.includes(actor)) throw missing();
        lockPair(Pair.of(parties.customer(),parties.providerAccount()));
        UUID existing=input.bookingId!=null?find("booking_id=?",input.bookingId):find("request_id=? AND provider_id=?",input.requestId,input.providerId);
        if (existing!=null) return existing;
        if (!parties(input.bookingId,input.requestId,input.providerId,true).writable()) throw conflict();
        return db.queryForObject("""
                INSERT INTO messaging.conversations(booking_id,request_id,customer_user_id,provider_id,provider_user_id)
                VALUES(?,?,?,?,?) RETURNING id
                """,UUID.class,input.bookingId,input.requestId,parties.customer(),parties.provider(),parties.providerAccount());
    }

    Page<Message> history(UUID actor, UUID thread, String cursor, UUID after, int limit) {
        own(actor,thread,false);
        check((cursor==null || after==null) && limit>=1 && limit<=50);
        if (after==null) return Page.query(db,"SELECT * FROM messaging.messages WHERE conversation_id=?",MESSAGE,cursor,limit,thread);
        Message anchor=message(thread,after);
        return new Page<>(db.query("""
                SELECT * FROM messaging.messages WHERE conversation_id=? AND (created_at,id)>(?,?)
                ORDER BY created_at,id LIMIT ?
                """,MESSAGE,thread,Timestamp.from(anchor.createdAt),after,limit),null);
    }

    UUID send(Actor actor, UUID id, Send input) {
        String body=text(input.body,2000);
        check(input.clientMessageId!=null);
        Thread initial=own(actor.id(),id,false);
        Blocks blocks=lockPair(Pair.of(actor.id(),initial.other(actor.id())));
        Thread thread=own(actor.id(),id,true);
        var existing=db.query("""
                SELECT * FROM messaging.messages WHERE conversation_id=? AND sender_user_id=? AND client_message_id=?
                """,MESSAGE,id,actor.id(),input.clientMessageId).stream().findFirst();
        if (existing.isPresent()) {
            if (!existing.get().body.equals(body)) throw new Failure(409,"IDEMPOTENCY_CONFLICT");
            return existing.get().id;
        }
        if (blocks.any() || !parties(thread.booking,thread.request,thread.provider,true).writable()) throw conflict();
        Message sent=db.query("""
                INSERT INTO messaging.messages(conversation_id,sender_user_id,sender_display_name,body,client_message_id,created_at)
                VALUES(?,?,?,?,?,greatest(clock_timestamp(),?::timestamptz+interval '1 microsecond')) RETURNING *
                """,MESSAGE,id,actor.id(),actor.displayName(),body,input.clientMessageId,
                thread.latest==null?null:Timestamp.from(thread.latest)).getFirst();
        db.update("UPDATE messaging.conversations SET last_message_at=? WHERE id=?",Timestamp.from(sent.createdAt),id);
        events.append("MessageSent",sent.id);
        return sent.id;
    }

    Message sent(UUID actor, UUID thread, UUID message) {
        own(actor,thread,false);
        return message(thread,message);
    }

    void read(UUID actor, UUID id, Read input) {
        own(actor,id,true);
        check(input.lastReadMessageId!=null);
        Message latest=message(id,input.lastReadMessageId);
        db.update("""
                INSERT INTO messaging.conversation_reads AS pointer(conversation_id,user_id,last_read_message_id) VALUES(?,?,?)
                ON CONFLICT(conversation_id,user_id) DO UPDATE SET last_read_message_id=excluded.last_read_message_id
                WHERE (SELECT (created_at,id)<(?,?) FROM messaging.messages WHERE id=pointer.last_read_message_id)
                """,id,actor,latest.id,Timestamp.from(latest.createdAt),latest.id);
    }

    View block(UUID actor, UUID id, Block input) {
        check(input.blocked!=null);
        Thread thread=own(actor,id,false);
        Pair pair=Pair.of(actor,thread.other(actor));
        lockPair(pair);
        String column=actor.equals(pair.first)?"first_blocked":"second_blocked";
        db.update("UPDATE messaging.contact_pairs SET "+column+"=? WHERE first_user_id=? AND second_user_id=?",
                input.blocked,pair.first,pair.second);
        return detail(actor,id);
    }

    Thread own(UUID actor, UUID id, boolean lock) {
        return db.query("SELECT * FROM messaging.conversations WHERE id=? AND (customer_user_id=? OR provider_user_id=?)"
                +(lock?" FOR UPDATE":""),THREAD,id,actor,actor).stream().findFirst().orElseThrow(Failure::missing);
    }

    Message message(UUID thread, UUID id) {
        return db.query("SELECT * FROM messaging.messages WHERE conversation_id=? AND id=?",MESSAGE,thread,id)
                .stream().findFirst().orElseThrow(Failure::missing);
    }

    private View view(UUID actor, Thread thread) {
        Parties parties=parties(thread.booking,thread.request,thread.provider,false);
        UUID other=thread.other(actor);
        Pair pair=Pair.of(actor,other);
        Blocks blocks=blocks(pair,false);
        UUID previous=parties.previousRequest()==null?null:find("request_id=? AND provider_id=?",parties.previousRequest(),thread.provider);
        long unread=db.queryForObject("""
                SELECT count(*) FROM messaging.messages message
                LEFT JOIN messaging.conversation_reads pointer ON pointer.conversation_id=message.conversation_id AND pointer.user_id=?
                LEFT JOIN messaging.messages seen ON seen.id=pointer.last_read_message_id
                WHERE message.conversation_id=? AND message.sender_user_id<>?
                    AND (seen.id IS NULL OR (message.created_at,message.id)>(seen.created_at,seen.id))
                """,Long.class,actor,thread.id,actor);
        return new View(thread.id,thread.booking,thread.request,thread.provider,previous,accounts.displayName(other),thread.latest,
                unread,blocks.any() || !parties.writable(),blocks.own(pair,actor));
    }

    private Parties parties(UUID booking, UUID request, UUID provider, boolean lock) {
        return (booking==null?bookings.request(request,provider,lock):bookings.booking(booking,lock)).orElseThrow(Failure::missing);
    }

    private UUID find(String criteria, Object... args) {
        return db.queryForList("SELECT id FROM messaging.conversations WHERE "+criteria,UUID.class,args).stream().findFirst().orElse(null);
    }

    Blocks lockPair(Pair pair) {
        db.update("INSERT INTO messaging.contact_pairs(first_user_id,second_user_id) VALUES(?,?) ON CONFLICT DO NOTHING",pair.first,pair.second);
        return blocks(pair,true);
    }

    private Blocks blocks(Pair pair, boolean lock) {
        return db.query("SELECT first_blocked,second_blocked FROM messaging.contact_pairs WHERE first_user_id=? AND second_user_id=?"
                +(lock?" FOR UPDATE":""),(row,index) -> new Blocks(row.getBoolean(1),row.getBoolean(2)),pair.first,pair.second)
                .stream().findFirst().orElse(new Blocks(false,false));
    }
}