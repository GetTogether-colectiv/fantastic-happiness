package com.gettogether.recap.internal;

import com.gettogether.events.EventSummary;
import com.gettogether.participation.ParticipationApi;
import com.gettogether.shared.EventCategory;
import com.gettogether.social.SocialApi;
import com.gettogether.users.UserSummary;
import com.gettogether.users.UsersApi;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FriendsAtEventsFinderTests {

    private static final long USER_ID = 1L;
    private static final long ANA = 2L;
    private static final long DAN = 3L;
    private static final long STRANGER = 4L;
    private static final Instant LAST_WEEK = Instant.parse("2026-11-27T17:00:00Z");

    private final SocialApi socialApi = mock(SocialApi.class);
    private final ParticipationApi participationApi = mock(ParticipationApi.class);
    private final UsersApi usersApi = mock(UsersApi.class);
    private final FriendsAtEventsFinder finder = new FriendsAtEventsFinder(socialApi, participationApi, usersApi);

    @Test
    void picksTheFriendWithTheMostSharedEventsAndIgnoresNonFriends() {
        when(socialApi.friendIds(USER_ID)).thenReturn(List.of(ANA, DAN));
        List<EventSummary> events = List.of(event(10, 0), event(11, 1), event(12, 2));
        going(10, USER_ID, ANA, DAN, STRANGER);
        going(11, USER_ID, ANA, STRANGER);
        going(12, USER_ID, ANA, STRANGER);
        when(usersApi.findById(ANA)).thenReturn(Optional.of(new UserSummary(ANA, "Ana Pop", "ana.png", "Cluj")));

        assertThat(finder.find(USER_ID, events))
                .isEqualTo(new FriendsAtEvents(new EventBuddy(ANA, "Ana Pop", "ana.png", 3), 3));
    }

    @Test
    void breaksATieByTheMostRecentSharedEvent() {
        when(socialApi.friendIds(USER_ID)).thenReturn(List.of(ANA, DAN));
        // Both share two events; Dan's last one (day 3) is more recent than Ana's (day 2).
        List<EventSummary> events = List.of(event(10, 0), event(11, 1), event(12, 2), event(13, 3));
        going(10, USER_ID, ANA, DAN);
        going(11, USER_ID, ANA);
        going(12, USER_ID);
        going(13, USER_ID, DAN);
        when(usersApi.findById(DAN)).thenReturn(Optional.of(new UserSummary(DAN, "Dan Ilie", null, "Cluj")));

        assertThat(finder.find(USER_ID, events).buddy()).isEqualTo(new EventBuddy(DAN, "Dan Ilie", null, 2));
    }

    @Test
    void needsAtLeastTwoSharedEvents() {
        when(socialApi.friendIds(USER_ID)).thenReturn(List.of(ANA));
        List<EventSummary> events = List.of(event(10, 0), event(11, 1));
        going(10, USER_ID, ANA);
        going(11, USER_ID);

        assertThat(finder.find(USER_ID, events)).isEqualTo(new FriendsAtEvents(null, 1));
    }

    @Test
    void countsEventsWithAnyFriendEvenWithoutABuddy() {
        when(socialApi.friendIds(USER_ID)).thenReturn(List.of(ANA, DAN));
        List<EventSummary> events = List.of(event(10, 0), event(11, 1), event(12, 2), event(13, 3));
        going(10, USER_ID, ANA);
        going(11, USER_ID, DAN, ANA);
        going(12, USER_ID, STRANGER);
        going(13, USER_ID);
        when(usersApi.findById(ANA)).thenReturn(Optional.of(new UserSummary(ANA, "Ana Pop", null, "Cluj")));

        // Event 11 had two friends but counts once; event 12 only had a stranger.
        assertThat(finder.find(USER_ID, events).eventsWithFriends()).isEqualTo(2);
    }

    @Test
    void skipsTheLookupsForAUserWithoutFriends() {
        when(socialApi.friendIds(USER_ID)).thenReturn(List.of());

        assertThat(finder.find(USER_ID, List.of(event(10, 0)))).isEqualTo(FriendsAtEvents.NONE);
        verify(participationApi, never()).listGoingUserIds(anyLong());
    }

    private void going(long eventId, Long... userIds) {
        when(participationApi.listGoingUserIds(eventId)).thenReturn(List.of(userIds));
    }

    private static EventSummary event(long id, int daysAfterLastWeek) {
        Instant start = LAST_WEEK.plus(Duration.ofDays(daysAfterLastWeek));
        return new EventSummary(id, "Event " + id, EventCategory.OTHER, start, start.plus(Duration.ofHours(2)),
                "Cluj-Napoca", "Form Space", null, null, null, null, 0, null);
    }
}
