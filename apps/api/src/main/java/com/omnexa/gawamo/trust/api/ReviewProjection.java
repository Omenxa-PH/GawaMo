package com.omnexa.gawamo.trust.api;

import java.time.Instant;
import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.omnexa.gawamo.shared.web.Page;

public interface ReviewProjection {
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Review(UUID id,UUID providerId,String reviewerDisplayName,int rating,String comment,Instant createdAt) {}
    record Rating(int count,Double average) {}

    Rating rating(UUID provider);
    Page<Review> visible(UUID provider,String cursor,int limit);
    boolean submitted(UUID booking);
}