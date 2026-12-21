package com.omnexa.gawamo.trust.internal;

import java.util.UUID;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;
import com.omnexa.gawamo.identity.api.Access;
import com.omnexa.gawamo.shared.Idempotency;
import com.omnexa.gawamo.shared.web.Page;
import com.omnexa.gawamo.trust.api.ReviewProjection.Review;
import static org.springframework.http.HttpStatus.CREATED;

@RestController
@RequestMapping("/api/v1")
class ReviewController {
    private final Access access;
    private final Reviews reviews;
    private final Idempotency keys;
    private final TransactionTemplate tx;

    ReviewController(Access access,Reviews reviews,Idempotency keys,TransactionTemplate tx) {
        this.access=access; this.reviews=reviews; this.keys=keys; this.tx=tx;
    }

    @PostMapping("/bookings/{id}/reviews") @ResponseStatus(CREATED)
    Review submit(@PathVariable UUID id,@RequestBody Reviews.Submit input,@RequestHeader("Idempotency-Key") UUID key) {
        UUID actor=access.verified().id();
        return tx.execute(ignored -> reviews.receipt(actor,id,keys.once(actor,"bookings/"+id+"/reviews",key,input,201,
                () -> reviews.create(actor,id,input))));
    }

    @GetMapping("/admin/reviews")
    Page<Reviews.ModerationView> queue(@RequestParam(required=false) Reviews.Visibility visibility,
                                      @RequestParam(required=false) String cursor,@RequestParam(defaultValue="20") int limit) {
        access.require("ADMIN_SUPPORT");
        return reviews.moderation(visibility,cursor,limit);
    }

    @PostMapping("/admin/reviews/{id}/hide")
    Reviews.ModerationView hide(@PathVariable UUID id,@RequestBody Reviews.Moderate input) {
        UUID actor=access.require("ADMIN_SUPPORT").id();
        return tx.execute(ignored -> reviews.moderate(actor,id,input,Reviews.Visibility.HIDDEN));
    }

    @PostMapping("/admin/reviews/{id}/restore")
    Reviews.ModerationView restore(@PathVariable UUID id,@RequestBody Reviews.Moderate input) {
        UUID actor=access.require("ADMIN_SUPPORT").id();
        return tx.execute(ignored -> reviews.moderate(actor,id,input,Reviews.Visibility.VISIBLE));
    }
}