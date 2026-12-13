package com.gettogether.events;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface EventsApi {

    Optional<EventDetails> findById(Long id);

    List<EventSummary> findByIds(Collection<Long> ids);

    /**
     * Events matching the query, minus the excluded ones, in the order the query asks for.
     */
    List<EventSummary> findUpcoming(Collection<Long> excludedIds, EventQuery query, int limit);

    boolean exists(Long id);

    /**
     * Events whose end time falls within the given period, both ends included.
     */
    List<EventDetails> findEndedBetween(Instant from, Instant to);
}
