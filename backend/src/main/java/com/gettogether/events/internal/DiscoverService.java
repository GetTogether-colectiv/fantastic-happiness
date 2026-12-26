package com.gettogether.events.internal;

import com.gettogether.events.EventQuery;
import com.gettogether.events.EventRanker;
import com.gettogether.events.EventSort;
import com.gettogether.events.EventSummary;
import com.gettogether.participation.ParticipationApi;
import com.gettogether.participation.ParticipationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
class DiscoverService {

    private final EventService eventService;
    private final EventRanker eventRanker;
    private final ParticipationApi participationApi;

    DiscoverService(EventService eventService, EventRanker eventRanker, ParticipationApi participationApi) {
        this.eventService = eventService;
        this.eventRanker = eventRanker;
        this.participationApi = participationApi;
    }

    Page<EventSummary> find(Long userId, EventQuery query, MapArea area, boolean hideJoined, Pageable pageable) {
        List<Long> excludedIds = hideJoined
                ? participationApi.listEventsFor(userId, ParticipationStatus.GOING)
                : List.of();
        if (query.sort() != EventSort.FOR_YOU) {
            return eventService.find(excludedIds, query, area, pageable);
        }
        List<EventSummary> ranked = eventRanker.rank(userId, eventService.findAll(excludedIds, query, area)).stream()
                .map(EventMapper::toSummary)
                .toList();
        int start = (int) Math.min(pageable.getOffset(), ranked.size());
        int end = Math.min(start + pageable.getPageSize(), ranked.size());
        return new PageImpl<>(ranked.subList(start, end), pageable, ranked.size());
    }
}
