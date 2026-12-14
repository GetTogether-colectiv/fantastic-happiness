package com.gettogether.participation;

import com.gettogether.shared.EventCategory;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface ParticipationApi {

    /**
     * Number of people going to each of the given events. Events nobody is going to are absent from the result.
     */
    Map<Long, Integer> countGoingByEventIds(Collection<Long> eventIds);

    Optional<ParticipationStatus> findStatus(Long userId, Long eventId);

    void setStatus(Long userId, Long eventId, ParticipationStatus status);

    void remove(Long userId, Long eventId);

    boolean isGoing(Long userId, Long eventId);

    List<Long> listGoingUserIds(Long eventId);

    List<Long> listEventsFor(Long userId, ParticipationStatus status);

    Map<ParticipationStatus, Long> countByStatus(Long userId);

    /**
     * Current swipe decisions created during the last 60 days, grouped by the category of the event.
     * Categories without recent decisions are absent from the result.
     */
    Map<EventCategory, CategorySwipeCounts> swipeCountsByCategory(Long userId);

    /**
     * Up to 20 users who share at least two going events with this user, most overlap first.
     */
    List<Long> similarUserIds(Long userId);

    Map<Long, List<Long>> goingEventIdsOf(Collection<Long> userIds);
}
