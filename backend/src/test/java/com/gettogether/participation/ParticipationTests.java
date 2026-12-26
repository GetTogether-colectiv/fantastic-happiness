package com.gettogether.participation;

import com.gettogether.TestcontainersConfiguration;
import com.gettogether.shared.EventCategory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@RecordApplicationEvents
@Transactional
class ParticipationTests {

    // Isolated IDs keep these persistence tests independent of the seeded participations.
    private static final long FIRST_USER = 999_991L;
    private static final long SECOND_USER = 999_992L;
    private static final long THIRD_USER = 999_993L;
    private static final long FIRST_EVENT = 999_991L;
    private static final long SECOND_EVENT = 999_992L;
    private static final long THIRD_EVENT = 999_993L;

    @Autowired
    private ParticipationApi participationApi;

    @Autowired
    private ApplicationEvents events;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void isGoingMatchesOnlyGoingParticipationForTheUserAndEvent() {
        assertThat(participationApi.isGoing(FIRST_USER, FIRST_EVENT)).isFalse();
        participationApi.setStatus(FIRST_USER, FIRST_EVENT, ParticipationStatus.NOT_INTERESTED);
        assertThat(participationApi.isGoing(FIRST_USER, FIRST_EVENT)).isFalse();
        participationApi.setStatus(FIRST_USER, FIRST_EVENT, ParticipationStatus.GOING);
        assertThat(participationApi.isGoing(FIRST_USER, FIRST_EVENT)).isTrue();
        assertThat(participationApi.isGoing(SECOND_USER, FIRST_EVENT)).isFalse();
        assertThat(participationApi.isGoing(FIRST_USER, SECOND_EVENT)).isFalse();
        participationApi.remove(FIRST_USER, FIRST_EVENT);
        assertThat(participationApi.isGoing(FIRST_USER, FIRST_EVENT)).isFalse();
    }

    @Test
    void listsOnlyGoingUsersForTheRequestedEvent() {
        participationApi.setStatus(FIRST_USER, FIRST_EVENT, ParticipationStatus.GOING);
        participationApi.setStatus(SECOND_USER, FIRST_EVENT, ParticipationStatus.GOING);
        participationApi.setStatus(THIRD_USER, FIRST_EVENT, ParticipationStatus.NOT_INTERESTED);
        participationApi.setStatus(THIRD_USER, SECOND_EVENT, ParticipationStatus.GOING);

        assertThat(participationApi.listGoingUserIds(FIRST_EVENT))
                .containsExactlyInAnyOrder(FIRST_USER, SECOND_USER);
        assertThat(participationApi.listGoingUserIds(THIRD_EVENT)).isEmpty();
    }

    @Test
    void listsOnlyTheUsersEventsWithTheRequestedStatus() {
        participationApi.setStatus(FIRST_USER, FIRST_EVENT, ParticipationStatus.GOING);
        participationApi.setStatus(FIRST_USER, SECOND_EVENT, ParticipationStatus.NOT_INTERESTED);
        participationApi.setStatus(SECOND_USER, THIRD_EVENT, ParticipationStatus.GOING);

        assertThat(participationApi.listEventsFor(FIRST_USER, ParticipationStatus.GOING)).containsExactly(FIRST_EVENT);
        assertThat(participationApi.listEventsFor(FIRST_USER, ParticipationStatus.NOT_INTERESTED))
                .containsExactly(SECOND_EVENT);
        assertThat(participationApi.listEventsFor(THIRD_USER, ParticipationStatus.GOING)).isEmpty();
    }

    @Test
    void publishesJoinedOnceForANewGoingParticipation() {
        participationApi.setStatus(FIRST_USER, FIRST_EVENT, ParticipationStatus.GOING);
        participationApi.setStatus(FIRST_USER, FIRST_EVENT, ParticipationStatus.GOING);

        assertThat(events.stream(EventJoined.class)).containsExactly(new EventJoined(FIRST_USER, FIRST_EVENT));
        assertThat(events.stream(EventLeft.class)).isEmpty();
    }

    @Test
    void publishesJoinedOnceWhenNotInterestedChangesToGoing() {
        participationApi.setStatus(FIRST_USER, FIRST_EVENT, ParticipationStatus.NOT_INTERESTED);
        events.clear();

        participationApi.setStatus(FIRST_USER, FIRST_EVENT, ParticipationStatus.GOING);
        participationApi.setStatus(FIRST_USER, FIRST_EVENT, ParticipationStatus.GOING);

        assertThat(events.stream(EventJoined.class)).containsExactly(new EventJoined(FIRST_USER, FIRST_EVENT));
        assertThat(events.stream(EventLeft.class)).isEmpty();
    }

    @Test
    void publishesLeftOnceWhenGoingChangesToNotInterested() {
        participationApi.setStatus(FIRST_USER, FIRST_EVENT, ParticipationStatus.GOING);
        events.clear();

        participationApi.setStatus(FIRST_USER, FIRST_EVENT, ParticipationStatus.NOT_INTERESTED);
        participationApi.setStatus(FIRST_USER, FIRST_EVENT, ParticipationStatus.NOT_INTERESTED);
        participationApi.remove(FIRST_USER, FIRST_EVENT);

        assertThat(events.stream(EventLeft.class)).containsExactly(new EventLeft(FIRST_USER, FIRST_EVENT));
        assertThat(events.stream(EventJoined.class)).isEmpty();
    }

    @Test
    void publishesLeftOnceWhenGoingIsDeleted() {
        participationApi.setStatus(FIRST_USER, FIRST_EVENT, ParticipationStatus.GOING);
        events.clear();

        participationApi.remove(FIRST_USER, FIRST_EVENT);
        participationApi.remove(FIRST_USER, FIRST_EVENT);

        assertThat(events.stream(EventLeft.class)).containsExactly(new EventLeft(FIRST_USER, FIRST_EVENT));
        assertThat(events.stream(EventJoined.class)).isEmpty();
    }

    @Test
    void publishesNothingForNotInterestedOrItsDeletion() {
        participationApi.setStatus(FIRST_USER, FIRST_EVENT, ParticipationStatus.NOT_INTERESTED);
        participationApi.setStatus(FIRST_USER, FIRST_EVENT, ParticipationStatus.NOT_INTERESTED);
        participationApi.remove(FIRST_USER, FIRST_EVENT);
        participationApi.remove(FIRST_USER, FIRST_EVENT);

        assertThat(events.stream(EventJoined.class)).isEmpty();
        assertThat(events.stream(EventLeft.class)).isEmpty();
    }

    @Test
    void publishesJoinedAgainAfterLeavingAndRejoining() {
        participationApi.setStatus(FIRST_USER, FIRST_EVENT, ParticipationStatus.GOING);
        participationApi.remove(FIRST_USER, FIRST_EVENT);
        participationApi.setStatus(FIRST_USER, FIRST_EVENT, ParticipationStatus.GOING);

        assertThat(events.stream(EventJoined.class)).containsExactly(
                new EventJoined(FIRST_USER, FIRST_EVENT), new EventJoined(FIRST_USER, FIRST_EVENT));
        assertThat(events.stream(EventLeft.class)).containsExactly(new EventLeft(FIRST_USER, FIRST_EVENT));
    }

    @Test
    void groupsTheGoingUsersByEventForTheRequestedUsers() {
        participationApi.setStatus(FIRST_USER, FIRST_EVENT, ParticipationStatus.GOING);
        participationApi.setStatus(SECOND_USER, FIRST_EVENT, ParticipationStatus.GOING);
        participationApi.setStatus(FIRST_USER, SECOND_EVENT, ParticipationStatus.GOING);
        participationApi.setStatus(SECOND_USER, SECOND_EVENT, ParticipationStatus.NOT_INTERESTED);
        participationApi.setStatus(THIRD_USER, THIRD_EVENT, ParticipationStatus.GOING);

        var eventsByUsers = participationApi.goingEventIdsOf(List.of(FIRST_USER, SECOND_USER));

        assertThat(eventsByUsers).containsOnlyKeys(FIRST_EVENT, SECOND_EVENT);
        assertThat(eventsByUsers.get(FIRST_EVENT)).containsExactlyInAnyOrder(FIRST_USER, SECOND_USER);
        assertThat(eventsByUsers.get(SECOND_EVENT)).containsExactly(FIRST_USER);
        assertThat(participationApi.goingEventIdsOf(List.of())).isEmpty();
    }

    @Test
    void countsRecentSwipesByTheJoinedEventCategory() {
        List<Long> sports = eventIds("SPORTS", 4);
        long oldMusic = eventIds("MUSIC", 1).getFirst();
        long recentlyChangedArt = eventIds("ART", 1).getFirst();
        Instant recent = Instant.now().minus(Duration.ofDays(1));
        Instant outsideWindow = Instant.now().minus(Duration.ofDays(61));

        insertParticipation(FIRST_USER, sports.get(0), "NOT_INTERESTED", recent);
        insertParticipation(FIRST_USER, sports.get(1), "NOT_INTERESTED", recent);
        insertParticipation(FIRST_USER, sports.get(2), "NOT_INTERESTED", recent);
        insertParticipation(FIRST_USER, sports.get(3), "GOING", recent);
        insertParticipation(FIRST_USER, oldMusic, "NOT_INTERESTED", outsideWindow);
        insertParticipation(FIRST_USER, recentlyChangedArt, "GOING", outsideWindow);
        insertParticipation(SECOND_USER, oldMusic, "NOT_INTERESTED", recent);
        participationApi.setStatus(FIRST_USER, recentlyChangedArt, ParticipationStatus.NOT_INTERESTED);

        assertThat(participationApi.swipeCountsByCategory(FIRST_USER))
                .containsOnlyKeys(EventCategory.SPORTS, EventCategory.ART)
                .containsEntry(EventCategory.SPORTS, new CategorySwipeCounts(3, 1))
                .containsEntry(EventCategory.ART, new CategorySwipeCounts(1, 0));
    }

    @Test
    void findsSimilarUsersBySharedGoingEvents() {
        long mostSimilar = 999_994L;
        long notSimilar = 999_995L;
        long ignoredNotInterested = 999_996L;

        going(FIRST_USER, FIRST_EVENT, SECOND_EVENT, THIRD_EVENT);
        going(SECOND_USER, FIRST_EVENT, SECOND_EVENT);
        going(mostSimilar, FIRST_EVENT, SECOND_EVENT, THIRD_EVENT);
        going(notSimilar, FIRST_EVENT);
        participationApi.setStatus(ignoredNotInterested, FIRST_EVENT, ParticipationStatus.NOT_INTERESTED);
        participationApi.setStatus(ignoredNotInterested, SECOND_EVENT, ParticipationStatus.NOT_INTERESTED);

        assertThat(participationApi.similarUserIds(FIRST_USER)).containsExactly(mostSimilar, SECOND_USER);
    }

    @Test
    void limitsSimilarUsersToTheTopTwenty() {
        going(FIRST_USER, FIRST_EVENT, SECOND_EVENT);
        for (long userId = 999_970L; userId <= 999_990L; userId++) {
            going(userId, FIRST_EVENT, SECOND_EVENT);
        }

        assertThat(participationApi.similarUserIds(FIRST_USER))
                .hasSize(20)
                .containsExactlyElementsOf(LongStream.rangeClosed(999_970L, 999_989L)
                        .boxed().toList());
    }

    private List<Long> eventIds(String category, int limit) {
        return jdbc.queryForList("select id from events where category = ? order by id limit ?",
                Long.class, category, limit);
    }

    private void insertParticipation(long userId, long eventId, String status, Instant createdAt) {
        jdbc.update("insert into participations (user_id, event_id, status, created_at) values (?, ?, ?, ?)",
                userId, eventId, status, Timestamp.from(createdAt));
    }

    private void going(long userId, long... eventIds) {
        for (long eventId : eventIds) {
            participationApi.setStatus(userId, eventId, ParticipationStatus.GOING);
        }
    }
}
