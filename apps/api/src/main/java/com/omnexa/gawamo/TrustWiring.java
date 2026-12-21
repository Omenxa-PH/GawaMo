package com.omnexa.gawamo;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import com.omnexa.gawamo.booking.api.BookingReviews;
import com.omnexa.gawamo.payments.api.CashDisputes;
import com.omnexa.gawamo.providers.api.ProviderRatings;
import com.omnexa.gawamo.trust.api.CashDisputeTransaction;
import com.omnexa.gawamo.trust.api.ReviewProjection;

@Configuration(proxyBeanMethods=false)
class TrustWiring {
    @Bean
    CashDisputeTransaction cashDisputeTransaction(CashDisputes cash) { return cash::dispute; }

    @Bean
    ProviderRatings providerRatings(ReviewProjection reviews) {
        return provider -> {
            var rating=reviews.rating(provider);
            return new ProviderRatings.Rating(rating.count(),rating.average());
        };
    }

    @Bean
    BookingReviews bookingReviews(ReviewProjection reviews) { return reviews::submitted; }
}