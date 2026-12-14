package com.gettogether.events.internal;

import com.gettogether.events.EventQuery;
import com.gettogether.events.EventRanker;
import com.gettogether.events.EventSort;
import com.gettogether.events.EventSummary;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
class DiscoverService {

    private final EventService eventService;
    private final EventRanker eventRanker;

    DiscoverService(EventService eventService, EventRanker eventRanker) {
        this.eventService = eventService;
        this.eventRanker = eventRanker;
    }

    Page<EventSummary> find(Long userId, EventQuery query, MapArea area, Pageable pageable) {
        if (query.sort() != EventSort.FOR_YOU) {
            return eventService.find(query, area, pageable);
        }
        List<EventSummary> ranked = eventRanker.rank(userId, eventService.findAll(query, area)).stream()
                .map(EventMapper::toSummary)
                .toList();
        int start = (int) Math.min(pageable.getOffset(), ranked.size());
        int end = Math.min(start + pageable.getPageSize(), ranked.size());
        return new PageImpl<>(ranked.subList(start, end), pageable, ranked.size());
    }
}
