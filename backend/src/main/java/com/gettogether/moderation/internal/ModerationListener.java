package com.gettogether.moderation.internal;

import com.gettogether.events.EventReviewApi;
import com.gettogether.events.EventSubmitted;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Runs the check in the background once the change is saved, so creating an event stays quick and no database
 * transaction waits for a model. Checks cut short by a restart are picked up again at startup.
 */
@Component
class ModerationListener implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ModerationListener.class);

    private final EventReviewApi reviewApi;
    private final EventModerator moderator;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    ModerationListener(EventReviewApi reviewApi, EventModerator moderator) {
        this.reviewApi = reviewApi;
        this.moderator = moderator;
    }

    @TransactionalEventListener
    void on(EventSubmitted submitted) {
        executor.execute(() -> check(submitted));
    }

    @Override
    public void run(ApplicationArguments args) {
        reviewApi.findAllAwaitingCheck().forEach(this::on);
    }

    private void check(EventSubmitted submitted) {
        try {
            reviewApi.findAwaitingCheck(submitted.eventId(), submitted.revision()).ifPresent(event -> {
                EventModerator.Outcome outcome = moderator.check(event);
                if (outcome.approved()) {
                    reviewApi.approve(event.id(), event.revision());
                } else {
                    reviewApi.flag(event.id(), event.revision(), outcome.reason());
                }
            });
        } catch (RuntimeException exception) {
            log.error("Could not check event {}; it is retried at the next start", submitted.eventId(), exception);
        }
    }

    @PreDestroy
    void stop() {
        executor.shutdownNow();
    }
}
