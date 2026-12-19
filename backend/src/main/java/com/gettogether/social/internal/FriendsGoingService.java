package com.gettogether.social.internal;

import com.gettogether.events.EventsApi;
import com.gettogether.participation.ParticipationApi;
import com.gettogether.participation.ParticipationStatus;
import com.gettogether.shared.NotFoundException;
import com.gettogether.social.SocialApi;
import com.gettogether.users.UserSummary;
import com.gettogether.users.UsersApi;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
class FriendsGoingService {

    private static final Comparator<UserSummary> BY_NAME = Comparator
            .comparing(UserSummary::displayName, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(UserSummary::id);

    private static final Comparator<FriendsEvent> MOST_FRIENDS_FIRST = Comparator
            .comparingInt((FriendsEvent item) -> item.friends().size()).reversed()
            .thenComparing(item -> item.event().startsAt())
            .thenComparing(item -> item.event().id());

    private final SocialApi socialApi;
    private final ParticipationApi participationApi;
    private final EventsApi eventsApi;
    private final UsersApi usersApi;

    FriendsGoingService(SocialApi socialApi, ParticipationApi participationApi, EventsApi eventsApi,
                        UsersApi usersApi) {
        this.socialApi = socialApi;
        this.participationApi = participationApi;
        this.eventsApi = eventsApi;
        this.usersApi = usersApi;
    }

    List<UserSummary> findFriendsGoing(Long userId, Long eventId) {
        if (!eventsApi.exists(eventId)) {
            throw new NotFoundException("Event " + eventId + " not found");
        }
        Set<Long> friendIds = new HashSet<>(socialApi.friendIds(userId));
        List<Long> friendsGoingIds = participationApi.listGoingUserIds(eventId).stream()
                .filter(friendIds::contains)
                .toList();
        return usersApi.findByIds(friendsGoingIds).stream().sorted(BY_NAME).toList();
    }

    List<FriendsEvent> findFriendsEvents(Long userId, int size, boolean hideJoined) {
        List<Long> friendIds = socialApi.friendIds(userId);
        Map<Long, List<Long>> friendIdsByEvent = participationApi.goingEventIdsOf(friendIds);
        if (friendIdsByEvent.isEmpty()) {
            return List.of();
        }
        Map<Long, UserSummary> friendsById = usersApi.findByIds(friendIds).stream()
                .collect(Collectors.toMap(UserSummary::id, Function.identity()));
        Set<Long> excludedIds = hideJoined
                ? Set.copyOf(participationApi.listEventsFor(userId, ParticipationStatus.GOING))
                : Set.of();
        Instant now = Instant.now();
        return eventsApi.findByIds(friendIdsByEvent.keySet()).stream()
                .filter(event -> event.endsAt().isAfter(now) && !excludedIds.contains(event.id()))
                .map(event -> new FriendsEvent(event, friendsOf(friendIdsByEvent.get(event.id()), friendsById)))
                .filter(item -> !item.friends().isEmpty())
                .sorted(MOST_FRIENDS_FIRST)
                .limit(size)
                .toList();
    }

    private static List<UserSummary> friendsOf(List<Long> friendIds, Map<Long, UserSummary> friendsById) {
        return friendIds.stream()
                .map(friendsById::get)
                .filter(Objects::nonNull)
                .sorted(BY_NAME)
                .toList();
    }
}