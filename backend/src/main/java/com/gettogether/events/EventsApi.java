package com.gettogether.events;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Only published events exist as far as this API is concerned. */
public interface EventsApi {

    Optional<EventDetails> findById(Long id);

    List<EventSummary> findByIds(Collection<Long> ids);

    /**
     * Matching candidates, without ordering or limiting. When notEndedOnly is set, use end > now
     * instead of the query's time selection. Availability is checked for the supplied caller.
     */
    List<EventSummary> findMatchingByIds(Collection<Long> ids, EventQuery query, boolean notEndedOnly,
                                         Long userId, boolean onlyAvailable);

    /**
     * Events matching the query, minus the excluded ones, in the order the query asks for.
     */
    List<EventSummary> findUpcoming(Collection<Long> excludedIds, EventQuery query, int limit);

    boolean exists(Long id);

    /**
     * The descriptions of the given events, by event id. Events without a description are left out.
     */
    Map<Long, String> findDescriptions(Collection<Long> ids);

    /**
     * Events whose end time falls within the given period, both ends included.
     */
    List<EventDetails> findEndedBetween(Instant from, Instant to);
}
