package com.gettogether.recommendation.internal;

import com.gettogether.events.EventSummary;
import com.gettogether.events.RankedEvent;
import com.gettogether.participation.ParticipationApi;
import com.gettogether.shared.EventCategory;
import com.gettogether.social.SocialApi;
import com.gettogether.users.UsersApi;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class SimpleScoringRecommenderTests {

    private static final long USER_ID = 1L;
    private static final long FRIEND_ID = 2L;
    private static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");
    private static final Instant IN_TWO_DAYS = NOW.plus(Duration.ofDays(2));
    private static final Instant IN_FIVE_DAYS = NOW.plus(Duration.ofDays(5));
    private static final Instant IN_TEN_DAYS = NOW.plus(Duration.ofDays(10));

    private final UsersApi usersApi = mock(UsersApi.class);
    private final SocialApi socialApi = mock(SocialApi.class);
    private final ParticipationApi participationApi = mock(ParticipationApi.class);
    private final SimpleScoringRecommender recommender =
            new SimpleScoringRecommender(usersApi, socialApi, participationApi);

    @Test
    void ranksCategoryMatchesAboveFriendsAboveEventsStartingSoon() {
        preferring(EventCategory.MUSIC);
        withFriendGoingTo(12L);
        EventSummary nothing = event(10L, EventCategory.FOOD, IN_TEN_DAYS);
        EventSummary soon = event(11L, EventCategory.FOOD, IN_TWO_DAYS);
        EventSummary withFriend = event(12L, EventCategory.FOOD, IN_TEN_DAYS);
        EventSummary preferred = event(13L, EventCategory.MUSIC, IN_TEN_DAYS);

        List<RankedEvent> ranked = recommender.rank(USER_ID, List.of(nothing, soon, withFriend, preferred), NOW);

        assertThat(ranked).extracting(item -> item.event().id()).containsExactly(13L, 12L, 11L, 10L);
        assertThat(ranked).extracting(RankedEvent::score).containsExactly(3, 2, 1, 0);
        assertThat(ranked).extracting(RankedEvent::forYou).containsExactly(true, false, false, false);
    }

    @Test
    void tagsOnlyCategoryMatchesEvenWhenOtherReasonsReachTheSameScore() {
        preferring(EventCategory.MUSIC);
        withFriendGoingTo(21L);
        EventSummary friendsAndSoon = event(21L, EventCategory.FOOD, IN_TWO_DAYS);
        EventSummary preferredLater = event(22L, EventCategory.MUSIC, IN_TEN_DAYS);

        List<RankedEvent> ranked = recommender.rank(USER_ID, List.of(preferredLater, friendsAndSoon), NOW);

        assertThat(ranked).extracting(RankedEvent::score).containsExactly(3, 3);
        assertThat(ranked).extracting(item -> item.event().id()).containsExactly(21L, 22L);
        assertThat(ranked).extracting(RankedEvent::forYou).containsExactly(false, true);
    }

    @Test
    void breaksTiesByStartTimeAndThenById() {
        withoutPreferencesOrFriends();
        EventSummary lowestIdButLatest = event(31L, EventCategory.FOOD, IN_TEN_DAYS);
        EventSummary sameTimeHigherId = event(33L, EventCategory.FOOD, IN_FIVE_DAYS);
        EventSummary sameTimeLowerId = event(32L, EventCategory.FOOD, IN_FIVE_DAYS);

        List<RankedEvent> ranked = recommender.rank(
                USER_ID, List.of(lowestIdButLatest, sameTimeHigherId, sameTimeLowerId), NOW);

        assertThat(ranked).extracting(item -> item.event().id()).containsExactly(32L, 33L, 31L);
        assertThat(ranked).extracting(RankedEvent::score).containsExactly(0, 0, 0);
        assertThat(ranked).extracting(RankedEvent::forYou).containsExactly(false, false, false);
    }

    @Test
    void loadsTheUserDataOnceForTheWholeList() {
        preferring(EventCategory.MUSIC);
        when(socialApi.friendIds(USER_ID)).thenReturn(List.of(FRIEND_ID));
        when(participationApi.goingEventIdsOf(List.of(FRIEND_ID))).thenReturn(Map.of());
        EventSummary first = event(41L, EventCategory.MUSIC, IN_TWO_DAYS);
        EventSummary second = event(42L, EventCategory.FOOD, IN_FIVE_DAYS);
        EventSummary third = event(43L, EventCategory.ART, IN_TEN_DAYS);

        recommender.rank(USER_ID, List.of(first, second, third), NOW);

        verify(usersApi, times(1)).preferredCategories(USER_ID);
        verify(socialApi, times(1)).friendIds(USER_ID);
        verify(participationApi, times(1)).goingEventIdsOf(List.of(FRIEND_ID));
        verifyNoMoreInteractions(usersApi, socialApi, participationApi);
    }

    @Test
    void returnsAnEmptyListWithoutLoadingAnything() {
        assertThat(recommender.rank(USER_ID, List.of(), NOW)).isEmpty();

        verifyNoInteractions(usersApi, socialApi, participationApi);
    }

    @Test
    void usesTheCurrentTimeWhenNoTimeIsGiven() {
        withoutPreferencesOrFriends();
        Instant now = Instant.now();
        EventSummary later = event(51L, EventCategory.FOOD, now.plus(Duration.ofDays(10)));
        EventSummary soon = event(52L, EventCategory.FOOD, now.plus(Duration.ofDays(1)));

        List<RankedEvent> ranked = recommender.rank(USER_ID, List.of(later, soon));

        assertThat(ranked).extracting(item -> item.event().id()).containsExactly(52L, 51L);
        assertThat(ranked).extracting(RankedEvent::score).containsExactly(1, 0);
    }

    private void preferring(EventCategory category) {
        when(usersApi.preferredCategories(USER_ID)).thenReturn(Set.of(category));
    }

    private void withFriendGoingTo(long eventId) {
        when(socialApi.friendIds(USER_ID)).thenReturn(List.of(FRIEND_ID));
        when(participationApi.goingEventIdsOf(List.of(FRIEND_ID))).thenReturn(Map.of(eventId, List.of(FRIEND_ID)));
    }

    private void withoutPreferencesOrFriends() {
        when(usersApi.preferredCategories(USER_ID)).thenReturn(Set.of());
        when(socialApi.friendIds(USER_ID)).thenReturn(List.of());
        when(participationApi.goingEventIdsOf(List.of())).thenReturn(Map.of());
    }

    private static EventSummary event(long id, EventCategory category, Instant startsAt) {
        EventSummary event = mock(EventSummary.class);
        when(event.id()).thenReturn(id);
        when(event.category()).thenReturn(category);
        when(event.startsAt()).thenReturn(startsAt);
        return event;
    }
}