package com.gettogether.events;

import java.util.List;
import java.util.Optional;

/**
 * For whoever checks submitted events automatically. A verdict only applies while the event still waits for that
 * check of that revision; otherwise it is ignored.
 */
public interface EventReviewApi {

    Optional<SubmittedEvent> findAwaitingCheck(Long eventId, int revision);

    /** Every event still waiting for its automatic check, for example because the application stopped meanwhile. */
    List<EventSubmitted> findAllAwaitingCheck();

    void approve(Long eventId, int revision);

    /** Leaves the event unpublished and puts it in the admins' queue with the reason. */
    void flag(Long eventId, int revision, String reason);
}
