package com.gettogether.participation.internal;

import com.gettogether.participation.CategorySwipeCounts;
import com.gettogether.participation.EventJoined;
import com.gettogether.participation.EventLeft;
import com.gettogether.participation.ParticipationApi;
import com.gettogether.participation.ParticipationStatus;
import com.gettogether.shared.EventCategory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
class ParticipationApiImpl implements ParticipationApi {

    private static final Duration SWIPE_HISTORY = Duration.ofDays(60);

    private final ParticipationRepository participationRepository;
    private final ApplicationEventPublisher eventPublisher;

    ParticipationApiImpl(ParticipationRepository participationRepository, ApplicationEventPublisher eventPublisher) {
        this.participationRepository = participationRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public Map<Long, Integer> countGoingByEventIds(Collection<Long> eventIds) {
        if (eventIds.isEmpty()) {
            return Map.of();
        }
        return participationRepository.countByEventIds(eventIds, ParticipationStatus.GOING).stream()
                .collect(Collectors.toMap(ParticipationCount::getEventId, count -> Math.toIntExact(count.getTotal())));
    }

    @Override
    public Optional<ParticipationStatus> findStatus(Long userId, Long eventId) {
        return participationRepository.findByUserIdAndEventId(userId, eventId).map(Participation::getStatus);
    }

    @Override
    @Transactional
    public void setStatus(Long userId, Long eventId, ParticipationStatus status) {
        Optional<Participation> existing = participationRepository.findByUserIdAndEventId(userId, eventId);
        ParticipationStatus previousStatus = existing.map(Participation::getStatus).orElse(null);
        Participation participation = existing.orElseGet(() -> new Participation(userId, eventId, status));
        participation.changeStatus(status);
        participationRepository.save(participation);

        if (previousStatus != status) {
            if (status == ParticipationStatus.GOING) {
                eventPublisher.publishEvent(new EventJoined(userId, eventId));
            } else if (previousStatus == ParticipationStatus.GOING) {
                eventPublisher.publishEvent(new EventLeft(userId, eventId));
            }
        }
    }

    @Override
    @Transactional
    public void remove(Long userId, Long eventId) {
        participationRepository.findByUserIdAndEventId(userId, eventId)
                .ifPresent(participation -> {
                    participationRepository.delete(participation);
                    if (participation.getStatus() == ParticipationStatus.GOING) {
                        eventPublisher.publishEvent(new EventLeft(userId, eventId));
                    }
                });
    }

    @Override
    public boolean isGoing(Long userId, Long eventId) {
        return participationRepository.existsByUserIdAndEventIdAndStatus(userId, eventId, ParticipationStatus.GOING);
    }

    @Override
    public List<Long> listGoingUserIds(Long eventId) {
        return participationRepository.findUserIdsByEventIdAndStatus(eventId, ParticipationStatus.GOING);
    }

    @Override
    public List<Long> listEventsFor(Long userId, ParticipationStatus status) {
        return participationRepository.findEventIdsByUserIdAndStatus(userId, status);
    }

    @Override
    public Map<ParticipationStatus, Long> countByStatus(Long userId) {
        Map<ParticipationStatus, Long> counts = new EnumMap<>(ParticipationStatus.class);
        for (ParticipationStatus status : ParticipationStatus.values()) {
            counts.put(status, 0L);
        }
        participationRepository.countByUserIdGroupedByStatus(userId)
                .forEach(count -> counts.put(count.getStatus(), count.getTotal()));
        return counts;
    }

    @Override
    public Map<EventCategory, CategorySwipeCounts> swipeCountsByCategory(Long userId) {
        return swipeCountsByCategory(userId, Instant.now().minus(SWIPE_HISTORY));
    }

    Map<EventCategory, CategorySwipeCounts> swipeCountsByCategory(Long userId, Instant since) {
        Map<EventCategory, long[]> totals = new EnumMap<>(EventCategory.class);
        participationRepository.countByUserIdAndCategorySince(userId, since).forEach(count -> {
            EventCategory category = EventCategory.valueOf(count.getCategory());
            ParticipationStatus status = ParticipationStatus.valueOf(count.getStatus());
            long[] categoryTotals = totals.computeIfAbsent(category, ignored -> new long[2]);
            categoryTotals[status == ParticipationStatus.NOT_INTERESTED ? 0 : 1] = count.getTotal();
        });
        Map<EventCategory, CategorySwipeCounts> result = new EnumMap<>(EventCategory.class);
        totals.forEach((category, counts) ->
                result.put(category, new CategorySwipeCounts(counts[0], counts[1])));
        return result;
    }

    @Override
    public List<Long> similarUserIds(Long userId) {
        return participationRepository.findSimilarUserIds(userId);
    }

    @Override
    public Map<Long, List<Long>> goingEventIdsOf(Collection<Long> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        return participationRepository.findEventUserIdsByUserIdsAndStatus(userIds, ParticipationStatus.GOING).stream()
                .collect(Collectors.groupingBy(EventUserIds::getEventId,
                        Collectors.mapping(EventUserIds::getUserId, Collectors.toList())));
    }
}
