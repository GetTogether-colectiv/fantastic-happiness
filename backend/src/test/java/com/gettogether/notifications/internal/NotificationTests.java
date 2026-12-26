package com.gettogether.notifications.internal;

import com.gettogether.TestJwtTokens;
import com.gettogether.TestcontainersConfiguration;
import com.gettogether.events.EventPublished;
import com.gettogether.posts.PostCreated;
import com.gettogether.posts.PostsApi;
import com.gettogether.shared.UserQueues;
import com.gettogether.social.FriendRequestAccepted;
import com.gettogether.social.FriendRequestCancelled;
import com.gettogether.social.FriendRequestDeclined;
import com.gettogether.social.FriendRequestSent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.scheduling.config.CronTask;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class NotificationTests {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TestJwtTokens tokens;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ApplicationEventPublisher publisher;
    @Autowired
    private TransactionTemplate transactions;
    @Autowired
    private NotificationService notificationService;
    @Autowired
    private ApplicationContext context;
    @MockitoSpyBean
    private PostsApi postsApi;
    @MockitoSpyBean
    private SimpMessagingTemplate messagingTemplate;

    private long organizer;
    private long techFan;
    private long musicFan;
    private long otherUser;
    private Long eventId;

    @BeforeEach
    void createUsersAndEvent() {
        organizer = createUser("organizer");
        techFan = createUser("tech-fan");
        musicFan = createUser("music-fan");
        otherUser = createUser("other");
        prefer(organizer, "TECH");
        prefer(techFan, "TECH");
        prefer(musicFan, "MUSIC");
        eventId = createEvent("Cluj Tech Meetup", "TECH", "now() + interval '2 days'", "now() + interval '3 days'");
    }

    @AfterEach
    void removeTestData() {
        List<Long> users = List.of(organizer, techFan, musicFan, otherUser);
        users.forEach(user -> {
            jdbc.update("DELETE FROM notifications WHERE user_id = ?", user);
            jdbc.update("DELETE FROM posts WHERE user_id = ?", user);
            jdbc.update("DELETE FROM participations WHERE user_id = ?", user);
        });
        jdbc.update("DELETE FROM events WHERE organizer_id = ?", organizer);
        users.forEach(user -> jdbc.update("DELETE FROM users WHERE id = ?", user));
    }

    @Test
    void newEventNotifiesUsersPreferringItsCategoryExceptTheOrganizer() {
        publishEventPublished();

        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(countFor(techFan, "NEW_EVENT")).isEqualTo(1));
        assertThat(countFor(organizer, "NEW_EVENT")).isZero();
        assertThat(countFor(musicFan, "NEW_EVENT")).isZero();
        assertThat(countFor(otherUser, "NEW_EVENT")).isZero();
        Map<String, Object> payload = jdbc.queryForMap(
                "SELECT payload ->> 'eventTitle' AS title, payload ->> 'category' AS category, "
                        + "payload ->> 'eventId' AS event_id FROM notifications WHERE user_id = ?", techFan);
        assertThat(payload).containsEntry("title", "Cluj Tech Meetup")
                .containsEntry("category", "TECH")
                .containsEntry("event_id", String.valueOf(eventId));
    }

    @Test
    void sameEventNeverNotifiesTheSameUserTwice() {
        publishEventPublished();
        publishEventPublished();

        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(countFor(techFan, "NEW_EVENT")).isEqualTo(1));
        await().during(Duration.ofSeconds(2)).atMost(TIMEOUT)
                .untilAsserted(() -> assertThat(countFor(techFan, "NEW_EVENT")).isEqualTo(1));
    }

    @Test
    void friendRequestNotifiesTheAddressee() {
        transactions.executeWithoutResult(status ->
                publisher.publishEvent(new FriendRequestSent(77L, organizer, otherUser)));

        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(countFor(otherUser, "FRIEND_REQUEST")).isEqualTo(1));
        assertThat(countFor(organizer, "FRIEND_REQUEST")).isZero();
        String name = jdbc.queryForObject(
                "SELECT payload ->> 'requesterName' FROM notifications WHERE user_id = ?", String.class, otherUser);
        assertThat(name).isEqualTo("organizer");
    }

    @Test
    void friendRequestIsPushedLiveToTheAddressee() {
        transactions.executeWithoutResult(status ->
                publisher.publishEvent(new FriendRequestSent(78L, organizer, otherUser)));

        verify(messagingTemplate, timeout(TIMEOUT.toMillis())).convertAndSendToUser(
                eq(Long.toString(otherUser)), eq(UserQueues.NOTIFICATIONS), argThat((LiveNotification live) ->
                        NotificationType.FRIEND_REQUEST.name().equals(live.type())
                                && Long.valueOf(organizer).equals(live.payload().get("requesterId"))));
        verify(messagingTemplate, never()).convertAndSendToUser(
                eq(Long.toString(organizer)), eq(UserQueues.NOTIFICATIONS), any(Object.class));
    }

    @Test
    void cancelledFriendRequestRemovesItsNotificationAndIsPushedLiveToTheAddressee() {
        insert(otherUser, "FRIEND_REQUEST", "{\"requestId\": 81, \"requesterId\": " + organizer + "}", "now()");
        insert(otherUser, "FRIEND_REQUEST", "{\"requestId\": 82, \"requesterId\": " + techFan + "}", "now()");

        transactions.executeWithoutResult(status ->
                publisher.publishEvent(new FriendRequestCancelled(81L, organizer, otherUser)));

        verify(messagingTemplate, timeout(TIMEOUT.toMillis())).convertAndSendToUser(
                eq(Long.toString(otherUser)), eq(UserQueues.NOTIFICATIONS), argThat((LiveNotification live) ->
                        LiveNotification.FRIEND_REQUEST_CANCELLED.equals(live.type())
                                && Long.valueOf(organizer).equals(live.payload().get("requesterId"))));
        assertThat(jdbc.queryForList("SELECT payload ->> 'requestId' FROM notifications WHERE user_id = ?",
                String.class, otherUser)).containsExactly("82");
    }

    @Test
    void acceptedFriendRequestIsPushedLiveToTheRequesterWithoutStoringANotification() {
        transactions.executeWithoutResult(status ->
                publisher.publishEvent(new FriendRequestAccepted(80L, organizer, otherUser)));

        verify(messagingTemplate, timeout(TIMEOUT.toMillis())).convertAndSendToUser(
                eq(Long.toString(organizer)), eq(UserQueues.NOTIFICATIONS), argThat((LiveNotification live) ->
                        LiveNotification.FRIEND_REQUEST_ACCEPTED.equals(live.type())
                                && Long.valueOf(otherUser).equals(live.payload().get("addresseeId"))));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications WHERE user_id = ?", Long.class,
                organizer)).isZero();
    }

    @Test
    void declinedFriendRequestIsPushedLiveToTheRequesterWithoutStoringANotification() {
        transactions.executeWithoutResult(status ->
                publisher.publishEvent(new FriendRequestDeclined(79L, organizer, otherUser)));

        verify(messagingTemplate, timeout(TIMEOUT.toMillis())).convertAndSendToUser(
                eq(Long.toString(organizer)), eq(UserQueues.NOTIFICATIONS), argThat((LiveNotification live) ->
                        LiveNotification.FRIEND_REQUEST_DECLINED.equals(live.type())
                                && Long.valueOf(otherUser).equals(live.payload().get("addresseeId"))));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications WHERE user_id = ?", Long.class,
                organizer)).isZero();
    }

    @Test
    void remindsOnlyAttendeesWhoHaveNotPostedAboutAnEventThatJustEnded() {
        long endedEvent = createEvent("Ended event", "OTHER", "now() - interval '5 hours'", "now() - interval '2 hours'");
        long oldEvent = createEvent("Old event", "OTHER", "now() - interval '4 days'", "now() - interval '3 days'");
        for (long event : new long[] {endedEvent, oldEvent}) {
            going(techFan, event);
            going(musicFan, event);
        }
        jdbc.update("INSERT INTO posts (user_id, event_id, rating) VALUES (?, ?, 5)", musicFan, endedEvent);

        notificationService.createRatingReminders(Instant.now());
        notificationService.createRatingReminders(Instant.now());

        assertThat(countFor(techFan, "RATE_EVENT")).isEqualTo(1);
        assertThat(countFor(musicFan, "RATE_EVENT")).isZero();
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM notifications WHERE user_id = ? AND payload ->> 'eventId' = ?",
                Integer.class, techFan, String.valueOf(oldEvent))).isZero();
    }

    @Test
    void doesNotRemindAgainOnceTheReminderWasRead() {
        long endedEvent = createEvent("Ended event", "OTHER", "now() - interval '5 hours'", "now() - interval '2 hours'");
        going(techFan, endedEvent);
        notificationService.createRatingReminders(Instant.now());
        jdbc.update("UPDATE notifications SET read_at = now() WHERE user_id = ?", techFan);

        notificationService.createRatingReminders(Instant.now());

        assertThat(countFor(techFan, "RATE_EVENT")).isEqualTo(1);
        assertThat(unreadFor(techFan)).isZero();
    }

    @Test
    void writingAPostMarksTheRatingReminderAsRead() {
        long endedEvent = createEvent("Ended event", "OTHER", "now() - interval '5 hours'", "now() - interval '2 hours'");
        going(techFan, endedEvent);
        notificationService.createRatingReminders(Instant.now());
        assertThat(unreadFor(techFan)).isEqualTo(1);

        transactions.executeWithoutResult(status -> publisher.publishEvent(new PostCreated(1L, endedEvent, techFan)));

        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(unreadFor(techFan)).isZero());
    }

    @Test
    void marksTheReminderReadWhenTheUserPostsWhileRemindersAreBeingCreated() {
        long endedEvent = createEvent("Ended event", "OTHER", "now() - interval '5 hours'", "now() - interval '2 hours'");
        going(techFan, endedEvent);
        // The first check finds no post; the second, after the reminder is committed, finds one.
        doReturn(Set.of(), Set.of(techFan)).when(postsApi).userIdsWhoPosted(endedEvent);

        notificationService.createRatingReminders(Instant.now());

        assertThat(countFor(techFan, "RATE_EVENT")).isEqualTo(1);
        assertThat(unreadFor(techFan)).isZero();
    }

    @Test
    void runsTheHourlyReminderJobOnItsOwnScheduler() {
        assertThat(context.getBean("notificationScheduler", ThreadPoolTaskScheduler.class).getThreadNamePrefix())
                .isEqualTo("notifications-");
        assertThat(context.getBean(ScheduledAnnotationBeanPostProcessor.class).getScheduledTasks())
                .anySatisfy(task -> assertThat(((CronTask) task.getTask()).getExpression()).isEqualTo("0 0 * * * *"));
    }

    @Test
    void listsOnlyMyNotificationsNewestFirst() throws Exception {
        long first = insert(techFan, "NEW_EVENT", "{\"eventId\": 1, \"eventTitle\": \"First\"}", "now() - interval '2 hours'");
        long second = insert(techFan, "NEW_EVENT", "{\"eventId\": 2, \"eventTitle\": \"Second\"}", "now() - interval '1 hour'");
        insert(otherUser, "NEW_EVENT", "{\"eventId\": 3, \"eventTitle\": \"Not mine\"}", "now()");

        list(techFan, "")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(second))
                .andExpect(jsonPath("$[0].type").value("NEW_EVENT"))
                .andExpect(jsonPath("$[0].payload.eventTitle").value("Second"))
                .andExpect(jsonPath("$[0].readAt").doesNotExist())
                .andExpect(jsonPath("$[1].id").value(first));
    }

    @Test
    void unreadOnlyHidesReadNotificationsAndCountMatches() throws Exception {
        long unread = insert(techFan, "NEW_EVENT", "{\"eventId\": 1}", "now() - interval '1 hour'");
        long read = insert(techFan, "NEW_EVENT", "{\"eventId\": 2}", "now()");
        jdbc.update("UPDATE notifications SET read_at = now() WHERE id = ?", read);

        list(techFan, "?unreadOnly=true")
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(unread));
        mockMvc.perform(get("/notifications/unread-count").header(HttpHeaders.AUTHORIZATION, tokens.bearer(techFan)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1));
    }

    @Test
    void marksOneNotificationAsRead() throws Exception {
        long id = insert(techFan, "NEW_EVENT", "{\"eventId\": 1}", "now()");

        markRead(techFan, id).andExpect(status().isNoContent());

        assertThat(unreadFor(techFan)).isZero();
    }

    @Test
    void cannotReadSomeoneElsesNotification() throws Exception {
        long id = insert(techFan, "NEW_EVENT", "{\"eventId\": 1}", "now()");

        markRead(otherUser, id).andExpect(status().isNotFound());

        assertThat(unreadFor(techFan)).isEqualTo(1);
    }

    @Test
    void marksAllMyNotificationsAsReadWithoutTouchingOthers() throws Exception {
        insert(techFan, "NEW_EVENT", "{\"eventId\": 1}", "now()");
        insert(techFan, "NEW_EVENT", "{\"eventId\": 2}", "now()");
        insert(otherUser, "NEW_EVENT", "{\"eventId\": 3}", "now()");

        mockMvc.perform(post("/notifications/read-all").header(HttpHeaders.AUTHORIZATION, tokens.bearer(techFan)))
                .andExpect(status().isNoContent());

        assertThat(unreadFor(techFan)).isZero();
        assertThat(unreadFor(otherUser)).isEqualTo(1);
    }

    @Test
    void requiresAuthentication() throws Exception {
        mockMvc.perform(get("/notifications")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/notifications/unread-count")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/notifications/1/read")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/notifications/read-all")).andExpect(status().isUnauthorized());
    }

    private void publishEventPublished() {
        transactions.executeWithoutResult(status ->
                publisher.publishEvent(new EventPublished(eventId, "TECH", organizer)));
    }

    private ResultActions list(long userId, String query) throws Exception {
        return mockMvc.perform(get("/notifications" + query).header(HttpHeaders.AUTHORIZATION, tokens.bearer(userId)));
    }

    private ResultActions markRead(long userId, long id) throws Exception {
        return mockMvc.perform(post("/notifications/{id}/read", id)
                .header(HttpHeaders.AUTHORIZATION, tokens.bearer(userId)));
    }

    private long createUser(String name) {
        return jdbc.queryForObject("""
                INSERT INTO users (display_name, email, password_hash)
                VALUES (?, ?, 'unused') RETURNING id
                """, Long.class, name, name + "-notifications@gettogether.test");
    }

    private void prefer(long userId, String category) {
        jdbc.update("INSERT INTO user_preferred_categories (user_id, category) VALUES (?, ?)", userId, category);
    }

    private long createEvent(String title, String category, String startsAt, String endsAt) {
        return jdbc.queryForObject("""
                INSERT INTO events (title, category, starts_at, ends_at, city, location_name, organizer_id)
                VALUES (?, ?, %s, %s, 'Cluj-Napoca', 'Test location', ?) RETURNING id
                """.formatted(startsAt, endsAt), Long.class, title, category, organizer);
    }

    private void going(long userId, long event) {
        jdbc.update("INSERT INTO participations (user_id, event_id, status) VALUES (?, ?, 'GOING')", userId, event);
    }

    private long insert(long userId, String type, String payload, String createdAt) {
        return jdbc.queryForObject("""
                INSERT INTO notifications (user_id, type, payload, created_at)
                VALUES (?, ?, ?::jsonb, %s) RETURNING id
                """.formatted(createdAt), Long.class, userId, type, payload);
    }

    private int countFor(long userId, String type) {
        return jdbc.queryForObject("SELECT count(*) FROM notifications WHERE user_id = ? AND type = ?",
                Integer.class, userId, type);
    }

    private int unreadFor(long userId) {
        return jdbc.queryForObject("SELECT count(*) FROM notifications WHERE user_id = ? AND read_at IS NULL",
                Integer.class, userId);
    }
}
