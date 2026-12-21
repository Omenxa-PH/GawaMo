package com.omnexa.gawamo.messaging.internal;

import java.io.IOException;
import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import com.omnexa.gawamo.identity.api.MailTokens;

@Component
@EnableScheduling
public class MailWorker {
    private final MailTokens tokens;
    private final OutboxClaims outbox;
    private final TransactionTemplate tx;
    private final LocalMailbox mailbox;

    MailWorker(MailTokens tokens,OutboxClaims outbox,TransactionTemplate tx,LocalMailbox mailbox) {
        this.tokens=tokens;
        this.outbox=outbox;
        this.tx=tx;
        this.mailbox=mailbox;
    }

    @Scheduled(fixedDelay=60000,initialDelay=30000)
    void cleanup() { tokens.expire(); }

    @Scheduled(fixedDelay=2000,initialDelay=2000)
    public void deliver() {
        if (!mailbox.configured()) return;
        for (var claim:outbox.claim(OutboxClaims.Queue.IDENTITY)) {
            try {
                var letter=tokens.read(claim.aggregate());
                if (letter.isPresent()) {
                    var value=letter.get();
                    mailbox.capture(claim.aggregate().toString(),value.recipient(),"GawaMo local account link",value.path()+"#token="+value.token());
                }
                tx.executeWithoutResult(s -> {
                    if (!outbox.current(claim)) return;
                    tokens.discard(claim.aggregate());
                    outbox.finish(claim,true);
                });
            } catch (RuntimeException | IOException failure) {
                outbox.finish(claim,false);
            }
        }
    }
}
