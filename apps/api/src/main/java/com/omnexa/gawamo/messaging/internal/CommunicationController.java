package com.omnexa.gawamo.messaging.internal;

import java.util.UUID;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;
import com.omnexa.gawamo.identity.api.Access;
import com.omnexa.gawamo.shared.Idempotency;
import com.omnexa.gawamo.shared.web.Page;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NO_CONTENT;

@RestController
@RequestMapping("/api/v1")
class CommunicationController {
    private final Access access;
    private final Conversations conversations;
    private final Notifications notifications;
    private final MessageReports reports;
    private final TransactionTemplate tx;
    private final Idempotency keys;

    CommunicationController(Access access, Conversations conversations, Notifications notifications, MessageReports reports,
                            TransactionTemplate tx, Idempotency keys) {
        this.access=access; this.conversations=conversations; this.notifications=notifications;
        this.reports=reports; this.tx=tx; this.keys=keys;
    }

    @GetMapping("/conversations")
    Page<Conversations.View> conversations(@RequestParam(required=false) String cursor,@RequestParam(defaultValue="20") int limit) {
        return conversations.list(access.verified().id(),cursor,limit);
    }

    @PostMapping("/conversations") @ResponseStatus(CREATED)
    Conversations.View open(@RequestHeader("Idempotency-Key") UUID key,@RequestBody Conversations.Open input) {
        UUID actor=access.verified().id();
        return tx.execute(ignored -> conversations.detail(actor,keys.once(actor,"conversations",key,input,201,
                () -> conversations.open(actor,input))));
    }

    @GetMapping("/conversations/{id}")
    Conversations.View conversation(@PathVariable UUID id) { return conversations.detail(access.verified().id(),id); }

    @GetMapping("/conversations/{id}/messages")
    Page<Conversations.Message> messages(@PathVariable UUID id,@RequestParam(required=false) String cursor,
                                        @RequestParam(required=false) UUID afterId,@RequestParam(defaultValue="20") int limit) {
        return conversations.history(access.verified().id(),id,cursor,afterId,limit);
    }

    @PostMapping("/conversations/{id}/messages") @ResponseStatus(CREATED)
    Conversations.Message send(@PathVariable UUID id,@RequestHeader("Idempotency-Key") UUID key,@RequestBody Conversations.Send input) {
        var actor=access.verified();
        return tx.execute(ignored -> conversations.sent(actor.id(),id,keys.once(actor.id(),"conversations/"+id+"/messages",key,input,201,
                () -> conversations.send(actor,id,input))));
    }

    @PostMapping("/conversations/{id}/read") @ResponseStatus(NO_CONTENT)
    void readConversation(@PathVariable UUID id,@RequestBody Conversations.Read input) {
        UUID actor=access.verified().id();
        tx.executeWithoutResult(ignored -> conversations.read(actor,id,input));
    }

    @PutMapping("/conversations/{id}/block")
    Conversations.View block(@PathVariable UUID id,@RequestBody Conversations.Block input) {
        UUID actor=access.verified().id();
        return tx.execute(ignored -> conversations.block(actor,id,input));
    }

    @PostMapping("/conversations/{id}/reports") @ResponseStatus(CREATED)
    MessageReports.Report report(@PathVariable UUID id,@RequestHeader("Idempotency-Key") UUID key,@RequestBody MessageReports.NewReport input) {
        UUID actor=access.verified().id();
        return tx.execute(ignored -> reports.receipt(actor,id,keys.once(actor,"conversations/"+id+"/reports",key,input,201,
                () -> reports.create(actor,id,input))));
    }

    @GetMapping("/admin/message-reports")
    Page<MessageReports.Report> reports(@RequestParam(required=false) String cursor,@RequestParam(defaultValue="20") int limit) {
        access.require("ADMIN_OPS");
        return reports.list(cursor,limit);
    }

    @PutMapping("/admin/message-reports/{id}/assignment") @ResponseStatus(NO_CONTENT)
    void assign(@PathVariable UUID id,@RequestBody MessageReports.Assignment input) {
        UUID actor=access.require("ADMIN_OPS").id();
        tx.executeWithoutResult(ignored -> reports.assign(actor,id,input));
    }

    @GetMapping("/admin/message-reports/{id}")
    MessageReports.Evidence evidence(@PathVariable UUID id) {
        UUID actor=access.require("ADMIN_SUPPORT").id();
        return tx.execute(ignored -> reports.evidence(actor,id));
    }

    @GetMapping("/notifications")
    Page<Notifications.View> notifications(@RequestParam(defaultValue="false") boolean unread,
                                            @RequestParam(required=false) String cursor,@RequestParam(defaultValue="20") int limit) {
        return notifications.list(access.verified().id(),unread,cursor,limit);
    }

    @PostMapping("/notifications/{id}/read") @ResponseStatus(NO_CONTENT)
    void readNotification(@PathVariable UUID id) { notifications.read(access.verified().id(),id); }
}