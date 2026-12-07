package com.gettogether.events.internal;

import com.gettogether.events.EventRanker;
import com.gettogether.events.EventSummary;
import com.gettogether.shared.EventCategory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

@Service
class DiscoverService {

    static final int CANDIDATE_LIMIT = 200;

    private final EventService eventService;
    private final EventRanker eventRanker;

    DiscoverService(EventService eventService, EventRanker eventRanker) {
        this.eventService = eventService;
        this.eventRanker = eventRanker;
    }

    Page<EventSummary> findUpcoming(Long userId, EventSort sort, EventCategory category, String city, Instant from,
                                    Instant to, MapArea area, String search, Pageable pageable) {
        if (sort == EventSort.SOONEST) {
            return eventService.findUpcoming(category, city, from, to, area, search, pageable);
        }
        Pageable candidatePage = PageRequest.of(0, CANDIDATE_LIMIT, pageable.getSort());
        List<EventSummary> candidates = eventService
                .findUpcoming(category, city, from, to, area, search, candidatePage).getContent();
        List<EventSummary> ranked = eventRanker.rank(userId, candidates).stream()
                .map(EventMapper::toSummary)
                .toList();
        int start = (int) Math.min(pageable.getOffset(), ranked.size());
        int end = Math.min(start + pageable.getPageSize(), ranked.size());
        return new PageImpl<>(ranked.subList(start, end), pageable, ranked.size());
    }
}