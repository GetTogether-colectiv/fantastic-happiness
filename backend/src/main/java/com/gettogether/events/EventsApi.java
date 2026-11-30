package com.gettogether.events;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface EventsApi {

    Optional<EventDetails> findById(Long id);

    List<EventSummary> findByIds(Collection<Long> ids);

    List<EventSummary> findUpcoming(Collection<Long> excludedIds, int limit);

    boolean exists(Long id);

    /**
     * Events whose end time falls within the given period, both ends included.
     */
    List<EventDetails> findEndedBetween(Instant from, Instant to);
}
