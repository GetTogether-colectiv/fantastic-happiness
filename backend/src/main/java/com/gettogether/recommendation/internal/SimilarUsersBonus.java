package com.gettogether.recommendation.internal;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/** Rewards events attended by users with overlapping participation history. */
class SimilarUsersBonus {

    private static final int MAX_BONUS = 3;

    private final Map<Long, Integer> similarUsersGoingByEvent = new HashMap<>();

    SimilarUsersBonus(Map<Long, List<Long>> similarUsersGoingByEvent) {
        similarUsersGoingByEvent.forEach((eventId, userIds) ->
                this.similarUsersGoingByEvent.put(eventId, new HashSet<>(userIds).size()));
    }

    int score(Long eventId) {
        return Math.min(MAX_BONUS, similarUsersGoing(eventId));
    }

    int similarUsersGoing(Long eventId) {
        return similarUsersGoingByEvent.getOrDefault(eventId, 0);
    }
}
