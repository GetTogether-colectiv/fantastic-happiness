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
class FriendsAtEventsFinder {

    // One shared event can be chance; two or more make a buddy.
    static final int MIN_SHARED_EVENTS = 2;

    private final SocialApi socialApi;
    private final ParticipationApi participationApi;
    private final UsersApi usersApi;

    FriendsAtEventsFinder(SocialApi socialApi, ParticipationApi participationApi, UsersApi usersApi) {
        this.socialApi = socialApi;
        this.participationApi = participationApi;
        this.usersApi = usersApi;
    }

    FriendsAtEvents find(Long userId, List<EventSummary> attendedEvents) {
        Set<Long> friendIds = new HashSet<>(socialApi.friendIds(userId));
        if (friendIds.isEmpty()) {
            return FriendsAtEvents.NONE;
        }
        int eventsWithFriends = 0;
        Map<Long, Integer> sharedEvents = new HashMap<>();
        Map<Long, Instant> lastSharedStart = new HashMap<>();
        for (EventSummary event : attendedEvents) {
            boolean friendWent = false;
            for (Long goingUserId : participationApi.listGoingUserIds(event.id())) {
                if (friendIds.contains(goingUserId)) {
                    friendWent = true;
                    sharedEvents.merge(goingUserId, 1, Integer::sum);
                    lastSharedStart.merge(goingUserId, event.startsAt(), (a, b) -> a.isAfter(b) ? a : b);
                }
            }
            if (friendWent) {
                eventsWithFriends++;
            }
        }
        return new FriendsAtEvents(buddy(sharedEvents, lastSharedStart).orElse(null), eventsWithFriends);
    }

    private Optional<EventBuddy> buddy(Map<Long, Integer> sharedEvents, Map<Long, Instant> lastSharedStart) {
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
