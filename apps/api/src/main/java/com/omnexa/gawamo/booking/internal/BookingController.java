package com.omnexa.gawamo.booking.internal;

import java.time.LocalDate;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;
import com.omnexa.gawamo.identity.api.*;
import com.omnexa.gawamo.shared.web.Page;
import static com.omnexa.gawamo.shared.web.Failure.check;
import static org.springframework.http.HttpStatus.CREATED;

@RestController
@RequestMapping("/api/v1")
class BookingController {
    private final Access access;
    private final Calendars calendars;
    private final Bookings bookings;
    private final Requests requests;
    private final Quotes quotes;
    private final Commands commands;

    BookingController(Access access,Calendars calendars,Bookings bookings,Requests requests,Quotes quotes,Commands commands) {
        this.access=access; this.calendars=calendars; this.bookings=bookings;
        this.requests=requests; this.quotes=quotes; this.commands=commands;
    }

    @GetMapping("/providers/me/schedule")
    Calendars.Schedule schedule() { return calendars.own(access.require("PROVIDER").id()); }

    @PutMapping("/providers/me/schedule")
    Calendars.Schedule replace(@RequestBody Calendars.Edit edit) {
        return calendars.replace(access.require("PROVIDER").id(),edit);
    }

    @GetMapping("/offerings/{id}/slots")
    Calendars.Slots slots(@PathVariable UUID id,@RequestParam LocalDate from,@RequestParam LocalDate to) {
        return calendars.slots(id,from,to);
    }

    private Actor participant(String as) {
        check(as.equals("customer") || as.equals("provider"));
        return access.require(as.equals("customer")?"CUSTOMER":"PROVIDER");
    }

    @GetMapping("/bookings")
    Page<Bookings.Summary> list(@RequestParam String as,@RequestParam(required=false) Bookings.Status status,
                                @RequestParam(required=false) String cursor,@RequestParam(defaultValue="20") int limit) {
        return bookings.list(participant(as),as.equals("customer"),status,cursor,limit);
    }

    @GetMapping("/bookings/{id}")
    Bookings.Detail booking(@PathVariable UUID id) { return bookings.detail(access.verified(),id); }

    @PostMapping("/bookings") @ResponseStatus(CREATED)
    Bookings.Detail direct(@RequestHeader("Idempotency-Key") UUID key,@RequestBody Bookings.Create body) {
        Actor actor=access.require("CUSTOMER");
        return commands.run(actor.id(),"bookings",key,body,201,() -> bookings.direct(actor,body),id -> bookings.detail(actor,id));
    }

    @PostMapping("/bookings/{id}/accept")
    Bookings.Detail accept(@PathVariable UUID id,@RequestHeader("Idempotency-Key") UUID key,@RequestBody Bookings.Expected body) {
        return change(access.require("PROVIDER"),id,key,Bookings.Action.ACCEPT,body.expectedVersion(),null,body);
    }

    @PostMapping("/bookings/{id}/decline")
    Bookings.Detail decline(@PathVariable UUID id,@RequestHeader("Idempotency-Key") UUID key,@RequestBody Bookings.Reason body) {
        return change(access.require("PROVIDER"),id,key,Bookings.Action.DECLINE,body.expectedVersion(),body.reason(),body);
    }

    @PostMapping("/bookings/{id}/cancel")
    Bookings.Detail cancel(@PathVariable UUID id,@RequestHeader("Idempotency-Key") UUID key,@RequestBody Bookings.Reason body) {
        return change(access.verified(),id,key,Bookings.Action.CANCEL,body.expectedVersion(),body.reason(),body);
    }

    @PostMapping("/bookings/{id}/start")
    Bookings.Detail start(@PathVariable UUID id,@RequestHeader("Idempotency-Key") UUID key,@RequestBody Bookings.Expected body) {
        return change(access.require("PROVIDER"),id,key,Bookings.Action.START,body.expectedVersion(),null,body);
    }

    @PostMapping("/bookings/{id}/request-completion")
    Bookings.Detail requestCompletion(@PathVariable UUID id,@RequestHeader("Idempotency-Key") UUID key,@RequestBody Bookings.Completion body) {
        return change(access.require("PROVIDER"),id,key,Bookings.Action.REQUEST_COMPLETION,body.expectedVersion(),body.note(),body);
    }

    @PostMapping("/bookings/{id}/confirm-completion")
    Bookings.Detail confirmCompletion(@PathVariable UUID id,@RequestHeader("Idempotency-Key") UUID key,@RequestBody Bookings.Expected body) {
        return change(access.require("CUSTOMER"),id,key,Bookings.Action.CONFIRM_COMPLETION,body.expectedVersion(),null,body);
    }

    private Bookings.Detail change(Actor actor,UUID id,UUID key,Bookings.Action action,Long version,String reason,Object body) {
        return commands.run(actor.id(),"bookings/"+id+"/"+action,key,body,200,
                () -> bookings.change(actor,id,action,version,reason),ref -> bookings.detail(actor,ref));
    }

    @GetMapping("/job-requests")
    Page<Requests.View> requests(@RequestParam String as,@RequestParam(required=false) Requests.State status,
                                @RequestParam(required=false) UUID categoryId,@RequestParam(required=false) String cursor,
                                @RequestParam(defaultValue="20") int limit) {
        return requests.list(participant(as),as.equals("customer"),status,categoryId,cursor,limit);
    }

    @PostMapping("/job-requests") @ResponseStatus(CREATED)
    Requests.View open(@RequestHeader("Idempotency-Key") UUID key,@RequestBody Requests.Create body) {
        Actor actor=access.require("CUSTOMER");
        return commands.run(actor.id(),"job-requests",key,body,201,() -> requests.open(actor,body),id -> requests.detail(actor,id));
    }

    @GetMapping("/job-requests/{id}")
    Requests.View job(@PathVariable UUID id) { return requests.detail(access.verified(),id); }

    @PostMapping("/job-requests/{id}/close")
    Requests.View close(@PathVariable UUID id,@RequestHeader("Idempotency-Key") UUID key,@RequestBody Bookings.Reason body) {
        Actor actor=access.require("CUSTOMER");
        return commands.run(actor.id(),"job-requests/"+id+"/close",key,body,200,
                () -> requests.close(actor,id,body),ref -> requests.detail(actor,ref));
    }

    @GetMapping("/job-requests/{id}/quotes")
    Page<Quotes.View> quotes(@PathVariable UUID id,@RequestParam(required=false) String cursor,
                            @RequestParam(defaultValue="20") int limit) {
        return quotes.list(access.verified(),id,cursor,limit);
    }

    @PostMapping("/job-requests/{id}/quotes") @ResponseStatus(CREATED)
    Quotes.View submit(@PathVariable UUID id,@RequestHeader("Idempotency-Key") UUID key,@RequestBody Quotes.Create body) {
        Actor actor=access.require("PROVIDER");
        return commands.run(actor.id(),"job-requests/"+id+"/quotes",key,body,201,
                () -> {
                    access.lockActiveForWork(actor.id());
                    return quotes.submit(actor,id,body);
                },ref -> quotes.own(actor,ref));
    }

    @PostMapping("/quotes/{id}/withdraw")
    Quotes.View withdraw(@PathVariable UUID id,@RequestHeader("Idempotency-Key") UUID key,@RequestBody Bookings.Expected body) {
        Actor actor=access.require("PROVIDER");
        return commands.run(actor.id(),"quotes/"+id+"/withdraw",key,body,200,
                () -> quotes.withdraw(actor,id,body.expectedVersion()),ref -> quotes.own(actor,ref));
    }

    @PostMapping("/quotes/{id}/accept")
    Bookings.Detail acceptQuote(@PathVariable UUID id,@RequestHeader("Idempotency-Key") UUID key,@RequestBody Quotes.Accept body) {
        Actor actor=access.require("CUSTOMER");
        return commands.run(actor.id(),"quotes/"+id+"/accept",key,body,200,
                () -> quotes.accept(actor,id,body),ref -> bookings.detail(actor,ref));
    }
}
