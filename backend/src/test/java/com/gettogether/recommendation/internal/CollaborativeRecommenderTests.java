package com.gettogether.recommendation.internal;

import com.gettogether.events.EventSummary;
import com.gettogether.events.RankedEvent;
import com.gettogether.participation.CategorySwipeCounts;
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
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class CollaborativeRecommenderTests {

    private static final long USER_ID = 1L;
    private static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");
    private static final Instant LATER = NOW.plus(Duration.ofDays(10));

    private final UsersApi usersApi = mock(UsersApi.class);
    private final SocialApi socialApi = mock(SocialApi.class);
    private final ParticipationApi participationApi = mock(ParticipationApi.class);
    private final CollaborativeRecommender recommender =
            new CollaborativeRecommender(usersApi, socialApi, participationApi);

    @Test
    void ranksARepeatedlySkippedCategoryLower() {
        withoutPreferencesOrFriends();
        when(participationApi.swipeCountsByCategory(USER_ID))
                .thenReturn(Map.of(EventCategory.SPORTS, new CategorySwipeCounts(9, 0)));
        when(participationApi.similarUserIds(USER_ID)).thenReturn(List.of());
        EventSummary sports = event(1L, EventCategory.SPORTS);
        EventSummary food = event(2L, EventCategory.FOOD);

        List<RankedEvent> ranked = recommender.rank(USER_ID, List.of(sports, food), NOW);

        assertThat(ranked).extracting(item -> item.event().id()).containsExactly(2L, 1L);
        assertThat(ranked).extracting(RankedEvent::score).containsExactly(0, -3);
    }

    @Test
    void ranksAnEventJoinedBySimilarUsersHigherAndKeepsTheirCount() {
        withoutPreferencesOrFriends();
        when(participationApi.swipeCountsByCategory(USER_ID)).thenReturn(Map.of());
        when(participationApi.similarUserIds(USER_ID)).thenReturn(List.of(10L, 11L, 12L, 13L));
        when(participationApi.goingEventIdsOf(List.of(10L, 11L, 12L, 13L)))
                .thenReturn(Map.of(2L, List.of(10L, 11L, 12L, 13L)));
        EventSummary plain = event(1L, EventCategory.FOOD);
        EventSummary popular = event(2L, EventCategory.FOOD);

        List<RankedEvent> ranked = recommender.rank(USER_ID, List.of(plain, popular), NOW);

        assertThat(ranked).extracting(item -> item.event().id()).containsExactly(2L, 1L);
        assertThat(ranked).extracting(RankedEvent::score).containsExactly(3, 0);
        assertThat(ranked).extracting(RankedEvent::similarUsersGoing).containsExactly(4, 0);
    }

    @Test
    void preservesTheOriginalCategoryFriendAndSoonScores() {
        when(usersApi.preferredCategories(USER_ID)).thenReturn(Set.of(EventCategory.MUSIC));
        when(socialApi.friendIds(USER_ID)).thenReturn(List.of(20L));
        when(participationApi.goingEventIdsOf(List.of(20L))).thenReturn(Map.of(2L, List.of(20L)));
        when(participationApi.swipeCountsByCategory(USER_ID)).thenReturn(Map.of());
        when(participationApi.similarUserIds(USER_ID)).thenReturn(List.of());
        EventSummary preferred = event(1L, EventCategory.MUSIC);
        EventSummary friend = event(2L, EventCategory.FOOD);
        EventSummary soon = event(3L, EventCategory.FOOD, NOW.plus(Duration.ofDays(1)));

        List<RankedEvent> ranked = recommender.rank(USER_ID, List.of(soon, friend, preferred), NOW);

        assertThat(ranked).extracting(item -> item.event().id()).containsExactly(1L, 2L, 3L);
        assertThat(ranked).extracting(RankedEvent::score).containsExactly(3, 2, 1);
        assertThat(ranked).extracting(RankedEvent::forYou).containsExactly(true, false, false);
    }

    @Test
    void returnsAnEmptyListWithoutLoadingUserData() {
        assertThat(recommender.rank(USER_ID, List.of(), NOW)).isEmpty();

        verifyNoInteractions(usersApi, socialApi, participationApi);
    }

    private void withoutPreferencesOrFriends() {
        when(usersApi.preferredCategories(USER_ID)).thenReturn(Set.of());
        when(socialApi.friendIds(USER_ID)).thenReturn(List.of());
    }

    private static EventSummary event(long id, EventCategory category) {
        return event(id, category, LATER);
    }

    private static EventSummary event(long id, EventCategory category, Instant startsAt) {
        EventSummary event = mock(EventSummary.class);
        when(event.id()).thenReturn(id);
        when(event.category()).thenReturn(category);
        when(event.startsAt()).thenReturn(startsAt);
        return event;
    }
}
