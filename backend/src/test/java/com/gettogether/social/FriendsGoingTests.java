package com.gettogether.social;

import com.gettogether.TestJwtTokens;
import com.gettogether.TestcontainersConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.ArrayList;
import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class FriendsGoingTests {

    private static final String NAME_PREFIX = "Goingtest";
    private static final String PASSWORD_HASH = "$2y$10$8RwEChWvA32vO5ycMdKDD.otPCR1PZ0LejeGqsh/nwRArp3GZvan.";
    private static final String ANA_AVATAR = "https://example.test/ana.png";
    private static final long UNKNOWN_EVENT_ID = 999_999L;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestJwtTokens tokens;

    @Autowired
    private JdbcTemplate jdbc;

    private final List<Long> createdUserIds = new ArrayList<>();
    private final List<Long> createdEventIds = new ArrayList<>();
    private Long me;
    private Long ana;
    private Long bogdan;
    private Long carla;
    private Long stranger;

    @BeforeEach
    void createUsersAndFriendships() {
        me = createUser("Me", null);
        ana = createUser("Ana", ANA_AVATAR);
        bogdan = createUser("Bogdan", null);
        carla = createUser("Carla", null);
        stranger = createUser("Stranger", null);
        createFriendship(me, ana, "ACCEPTED");
        createFriendship(bogdan, me, "ACCEPTED");
        createFriendship(me, carla, "PENDING");
    }

    @AfterEach
    void removeTestData() {
        for (Long eventId : createdEventIds) {
            jdbc.update("DELETE FROM participations WHERE event_id = ?", eventId);
            jdbc.update("DELETE FROM events WHERE id = ?", eventId);
        }
        for (Long userId : createdUserIds) {
            jdbc.update("DELETE FROM friendships WHERE requester_id = ? OR addressee_id = ?", userId, userId);
            jdbc.update("DELETE FROM users WHERE id = ?", userId);
        }
        createdEventIds.clear();
        createdUserIds.clear();
    }

    @Test
    void listsOnlyTheFriendsWhoAreGoingSortedByName() throws Exception {
        Long eventId = createEvent("Everyone", 24, 26);
        goingTo(eventId, bogdan, ana, carla, stranger, me);

        friendsGoing(me, eventId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(ana))
                .andExpect(jsonPath("$[0].displayName").value(NAME_PREFIX + " Ana"))
                .andExpect(jsonPath("$[0].avatarUrl").value(ANA_AVATAR))
                .andExpect(jsonPath("$[1].id").value(bogdan));
    }

    @Test
    void ignoresFriendsWhoAreNotGoing() throws Exception {
        Long eventId = createEvent("Mixed", 24, 26);
        goingTo(eventId, ana);
        jdbc.update("INSERT INTO participations (user_id, event_id, status) VALUES (?, ?, 'NOT_INTERESTED')",
                bogdan, eventId);

        friendsGoing(me, eventId)
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(ana));
    }

    @Test
    void isEmptyWhenOnlyNonFriendsAreGoing() throws Exception {
        Long eventId = createEvent("Strangers", 24, 26);
        goingTo(eventId, stranger, carla, me);

        friendsGoing(me, eventId).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        friendsGoing(stranger, eventId).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void rejectsAnUnknownEvent() throws Exception {
        friendsGoing(me, UNKNOWN_EVENT_ID).andExpect(status().isNotFound());
    }

    @Test
    void friendsGoingNeedsASignedInUser() throws Exception {
        mockMvc.perform(get("/events/{id}/friends-going", createEvent("Private", 24, 26)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void listsUpcomingFriendsEventsWithTheMostFriendsFirstThenByStart() throws Exception {
        Long both = createEvent("Both friends", 72, 75);
        Long early = createEvent("Early", 24, 26);
        Long late = createEvent("Late", 48, 50);
        Long inProgress = createEvent("In progress", -1, 1);
        Long past = createEvent("Past", -48, -24);
        Long strangers = createEvent("Strangers", 10, 12);
        Long mine = createEvent("Only me", 5, 6);
        goingTo(both, ana, bogdan);
        goingTo(early, ana);
        goingTo(late, bogdan);
        goingTo(inProgress, bogdan);
        goingTo(past, ana, bogdan);
        goingTo(strangers, stranger, carla);
        goingTo(mine, me);

        friendsEvents(me, 10)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(4)))
                .andExpect(jsonPath("$[0].event.id").value(both))
                .andExpect(jsonPath("$[0].event.title").value("Both friends"))
                .andExpect(jsonPath("$[0].friends", hasSize(2)))
                .andExpect(jsonPath("$[0].friends[0].id").value(ana))
                .andExpect(jsonPath("$[0].friends[1].id").value(bogdan))
                .andExpect(jsonPath("$[1].event.id").value(inProgress))
                .andExpect(jsonPath("$[1].friends", hasSize(1)))
                .andExpect(jsonPath("$[1].friends[0].id").value(bogdan))
                .andExpect(jsonPath("$[2].event.id").value(early))
                .andExpect(jsonPath("$[2].friends[0].id").value(ana))
                .andExpect(jsonPath("$[3].event.id").value(late));
    }

    @Test
    void limitsTheNumberOfFriendsEvents() throws Exception {
        Long both = createEvent("Both friends", 72, 75);
        Long early = createEvent("Early", 24, 26);
        Long late = createEvent("Late", 48, 50);
        goingTo(both, ana, bogdan);
        goingTo(early, ana);
        goingTo(late, bogdan);

        friendsEvents(me, 2)
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].event.id").value(both))
                .andExpect(jsonPath("$[1].event.id").value(early));
        friendsEvents(me, 0).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void hidesJoinedEventsUnlessAskedWithoutShorteningTheList() throws Exception {
        Long joined = createEvent("Joined", 24, 26);
        Long other = createEvent("Other", 48, 50);
        goingTo(joined, ana, bogdan, me);
        goingTo(other, ana);

        friendsEvents(me, 1)
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].event.id").value(other));
        mockMvc.perform(get("/me/friends-events").param("hideJoined", "false")
                        .header(HttpHeaders.AUTHORIZATION, tokens.bearer(me)))
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].event.id").value(joined))
                .andExpect(jsonPath("$[1].event.id").value(other));
    }

    @Test
    void friendsEventsIsEmptyWhenNoFriendIsGoingAnywhere() throws Exception {
        goingTo(createEvent("Strangers", 24, 26), stranger, carla);

        friendsEvents(me, 10).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        friendsEvents(stranger, 10).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void friendsEventsNeedsASignedInUser() throws Exception {
        mockMvc.perform(get("/me/friends-events")).andExpect(status().isUnauthorized());
    }

    private Long createUser(String name, String avatarUrl) {
        Long id = jdbc.queryForObject("""
                INSERT INTO users (display_name, email, password_hash, avatar_url)
                VALUES (?, gen_random_uuid() || '@friends-going.test', ?, ?)
                RETURNING id
                """, Long.class, NAME_PREFIX + " " + name, PASSWORD_HASH, avatarUrl);
        createdUserIds.add(id);
        return id;
    }

    private void createFriendship(Long requesterId, Long addresseeId, String status) {
        jdbc.update("INSERT INTO friendships (requester_id, addressee_id, status) VALUES (?, ?, ?)",
                requesterId, addresseeId, status);
    }

    private Long createEvent(String title, int startsInHours, int endsInHours) {
        Long id = jdbc.queryForObject("""
                INSERT INTO events (title, category, starts_at, ends_at, city, location_name, organizer_id)
                VALUES (?, 'OTHER', now() + ? * interval '1 hour', now() + ? * interval '1 hour',
                        'Cluj-Napoca', 'Test location', ?)
                RETURNING id
                """, Long.class, title, startsInHours, endsInHours, me);
        createdEventIds.add(id);
        return id;
    }

    private void goingTo(Long eventId, Long... userIds) {
        for (Long userId : userIds) {
            jdbc.update("INSERT INTO participations (user_id, event_id, status) VALUES (?, ?, 'GOING')",
                    userId, eventId);
        }
    }

    private ResultActions friendsGoing(Long userId, long eventId) throws Exception {
        return mockMvc.perform(get("/events/{id}/friends-going", eventId)
                .header(HttpHeaders.AUTHORIZATION, tokens.bearer(userId)));
    }

    private ResultActions friendsEvents(Long userId, int size) throws Exception {
        return mockMvc.perform(get("/me/friends-events").param("size", String.valueOf(size))
                .header(HttpHeaders.AUTHORIZATION, tokens.bearer(userId)));
    }
}