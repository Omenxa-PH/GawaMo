package com.omnexa.gawamo.messaging.internal;

import java.time.Clock;
import java.io.IOException;
import java.util.UUID;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import com.omnexa.gawamo.identity.api.MailTokens;
import com.omnexa.gawamo.booking.api.CommunicationBookings;
import com.omnexa.gawamo.identity.api.CommunicationAccounts;
import com.omnexa.gawamo.providers.api.ApplicationNotices;

public final class DeliveryFixture {
    private DeliveryFixture() {}

    public static MailWorker identity(MailTokens tokens, JdbcTemplate db, TransactionTemplate tx, Environment env) {
        return new MailWorker(tokens,new OutboxClaims(db,Clock.systemUTC()),tx,new LocalMailbox(env));
    }

    public static NoticeWorker notices(ApplicationContext context, Environment env) {
        return new NoticeWorker(context.getBean(JdbcTemplate.class),context.getBean(TransactionTemplate.class),
                context.getBean(OutboxClaims.class),new LocalMailbox(env),context.getBean(CommunicationBookings.class),
                context.getBean(ApplicationNotices.class),context.getBean(CommunicationAccounts.class),context.getBean(Conversations.class));
    }

    public static void captureBeforeAcknowledging(Environment env, UUID event, UUID recipient, String email) throws IOException {
        new LocalMailbox(env).capture(event+"-"+recipient,email,"GawaMo booking confirmed","/notifications");
    }
}