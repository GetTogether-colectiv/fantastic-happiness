package com.gettogether.recap.internal;

import com.gettogether.events.EventSummary;
import com.gettogether.participation.ParticipationApi;
import com.gettogether.social.SocialApi;
import com.gettogether.users.UsersApi;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Component
class EventBuddyFinder {

    // One shared event can be chance; two or more make a buddy.
    static final int MIN_SHARED_EVENTS = 2;

    private final SocialApi socialApi;
    private final ParticipationApi participationApi;
    private final UsersApi usersApi;

    EventBuddyFinder(SocialApi socialApi, ParticipationApi participationApi, UsersApi usersApi) {
        this.socialApi = socialApi;
        this.participationApi = participationApi;
        this.usersApi = usersApi;
    }

    /** The friend who went to the most of these events (at least {@link #MIN_SHARED_EVENTS}), if any. */
    Optional<EventBuddy> find(Long userId, List<EventSummary> attendedEvents) {
        Set<Long> friendIds = new HashSet<>(socialApi.friendIds(userId));
        if (friendIds.isEmpty()) {
            return Optional.empty();
        }
        Map<Long, Integer> sharedEvents = new HashMap<>();
        Map<Long, Instant> lastSharedStart = new HashMap<>();
        for (EventSummary event : attendedEvents) {
            for (Long goingUserId : participationApi.listGoingUserIds(event.id())) {
                if (friendIds.contains(goingUserId)) {
                    sharedEvents.merge(goingUserId, 1, Integer::sum);
                    lastSharedStart.merge(goingUserId, event.startsAt(), (a, b) -> a.isAfter(b) ? a : b);
                }
            }
        }
        // Like the other favorites, a tie goes to the friend shared with most recently.
        Comparator<Long> mostSharedFirst = Comparator.<Long>comparingInt(sharedEvents::get)
                .thenComparing(lastSharedStart::get);
        return sharedEvents.keySet().stream()
                .filter(friendId -> sharedEvents.get(friendId) >= MIN_SHARED_EVENTS)
                .max(mostSharedFirst)
                .flatMap(friendId -> usersApi.findById(friendId)
                        .map(friend -> new EventBuddy(friend.id(), friend.displayName(), friend.avatarUrl(),
                                sharedEvents.get(friendId))));
    }
}
