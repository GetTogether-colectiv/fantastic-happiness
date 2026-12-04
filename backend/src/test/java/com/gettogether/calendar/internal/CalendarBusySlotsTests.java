package com.gettogether.calendar.internal;

import com.gettogether.TestJwtTokens;
import com.gettogether.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"app.google.client-id=dummy-id", "app.google.client-secret=dummy-secret"})
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, CalendarOAuthTests.GoogleMockConfiguration.class})
class CalendarBusySlotsTests {

    private static final String PATH = "/api/calendar/busy-slots";
    private static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final String FREEBUSY_URL = "https://www.googleapis.com/calendar/v3/freeBusy";
    private static final String USERINFO_URL = "https://openidconnect.googleapis.com/v1/userinfo";
    private static final String FROM = "2030-01-01T10:00:00Z";
    private static final String TO = "2030-01-01T16:00:00Z";
    private static final long USER = 1L;
    private static final long OTHER = 2L;
    private static final String ACCESS = "dummy-old-access";
    private static final String REFRESH = "dummy-old-refresh";
    private static final String NEW_ACCESS = "dummy-new-access";
    private static final String NEW_REFRESH = "dummy-new-refresh";
    private static final Instant EXPIRED = Instant.parse("2020-01-01T00:00:00Z");
    private static final Instant VALID = Instant.parse("2099-01-01T00:00:00Z");
    private static final String EMPTY = "{\"calendars\":{\"primary\":{\"busy\":[]}}}";
    private static final String REFRESHED = """
            {"access_token":"dummy-new-access","expires_in":3600}
            """;

    @Autowired private CalendarConnectionRepository repository;
    @Autowired private CalendarCredentials credentials;
    @Autowired private GoogleOAuthProperties properties;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private MockMvc mvc;
    @Autowired private MockRestServiceServer google;
    @Autowired private TestJwtTokens tokens;

    @BeforeEach
    void resetFixtures() {
        repository.deleteAll();
        google.reset();
    }

    @Test
    void returnsOnlySortedBusyIntervalsClippedToTheRequestedWindowForTheCaller() throws Exception {
        save(USER, VALID);
        repository.save(new CalendarConnection(OTHER, "other@example.test", "other-access", "other-refresh", VALID));
        expectFreeBusy(ACCESS, """
                {"calendars":{"someone@example.test":{"busy":[
                    {"start":"2030-01-01T15:00:00Z","end":"2030-01-01T17:00:00Z","summary":"Private"},
                    {"start":"2030-01-01T09:00:00Z","end":"2030-01-01T11:00:00Z"}
                ]}}}
                """);

        var response = mvc.perform(busySlots(USER)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].start").value(FROM))
                .andExpect(jsonPath("$[0].end").value("2030-01-01T11:00:00Z"))
                .andExpect(jsonPath("$[1].start").value("2030-01-01T15:00:00Z"))
                .andExpect(jsonPath("$[1].end").value(TO))
                .andReturn().getResponse();
        assertThat(response.getHeader(HttpHeaders.CACHE_CONTROL)).isEqualTo("no-store");
        assertThat(response.getContentAsString()).doesNotContain("Private", "@example.test", ACCESS, REFRESH);
        google.verify();
    }

    @Test
    void returnsEmptyOnlyWhenGoogleReportsNoBusyIntervals() throws Exception {
        save(USER, VALID);
        expectFreeBusy(ACCESS, EMPTY);
        mvc.perform(busySlots(USER)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        google.verify();
    }

    @Test
    void rejectsUnauthenticatedInvalidAndDisconnectedRequestsBeforeCallingGoogle() throws Exception {
        save(OTHER, VALID);
        mvc.perform(get(PATH).contextPath("/api").param("from", FROM).param("to", TO))
                .andExpect(status().isUnauthorized());
        mvc.perform(request(USER).param("from", FROM)).andExpect(status().isBadRequest());
        mvc.perform(request(USER).param("from", "not-a-date").param("to", TO)).andExpect(status().isBadRequest());
        mvc.perform(request(USER).param("from", TO).param("to", FROM)).andExpect(status().isBadRequest());
        mvc.perform(request(USER).param("from", FROM).param("to", FROM)).andExpect(status().isBadRequest());
        mvc.perform(busySlots(USER).header("X-User-Id", OTHER)).andExpect(status().isConflict());
        google.verify();
    }

    @Test
    void commitsRefreshEvenWhenFreeBusyFailsAndKeepsTheOriginalRefreshToken() throws Exception {
        CalendarConnection old = save(USER, EXPIRED);
        expectRefresh(REFRESHED);
        google.expect(requestTo(FREEBUSY_URL)).andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + NEW_ACCESS))
                .andRespond(withStatus(HttpStatus.BAD_GATEWAY).body("dummy-private-provider-body"));

        var response = mvc.perform(busySlots(USER)).andExpect(status().isBadGateway()).andReturn().getResponse();
        assertThat(response.getContentAsString()).doesNotContain("dummy-private-provider-body", NEW_ACCESS, REFRESH);
        CalendarConnection updated = repository.findById(USER).orElseThrow();
        assertThat(updated.getAccessToken()).isEqualTo(NEW_ACCESS);
        assertThat(updated.getRefreshToken()).isEqualTo(REFRESH);
        assertThat(updated.getExpiresAt()).isAfter(Instant.now());
        assertThat(updated.getGoogleEmail()).isEqualTo(old.getGoogleEmail());
        assertThat(updated.getConnectedAt()).isEqualTo(old.getConnectedAt());
        google.verify();
    }

    @Test
    void retriesAnUnauthorizedFreeBusyCallOnceAndPersistsRotatedRefreshToken() throws Exception {
        save(USER, VALID);
        google.expect(requestTo(FREEBUSY_URL)).andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        expectRefresh("""
                {"access_token":"dummy-new-access","refresh_token":"dummy-new-refresh","expires_in":3600}
                """);
        expectFreeBusy(NEW_ACCESS, EMPTY);

        mvc.perform(busySlots(USER)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        assertThat(repository.findById(USER).orElseThrow().getRefreshToken()).isEqualTo(NEW_REFRESH);
        google.verify();
    }

    @Test
    void commitsRemovalAfterInvalidGrantAndLeavesTheOtherUsersConnectionIntact() throws Exception {
        save(USER, EXPIRED);
        save(OTHER, EXPIRED);
        google.expect(requestTo(TOKEN_URL)).andRespond(withStatus(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\":\"invalid_grant\",\"error_description\":\"dummy-private-provider-body\"}"));

        mvc.perform(busySlots(USER)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Reconnect Google Calendar to check availability"));
        assertThat(repository.findById(USER)).isEmpty();
        assertThat(repository.findById(OTHER)).isPresent();
        google.verify();
    }

    @Test
    void preservesConnectionOnOtherRefreshErrorsAndWhenGoogleCredentialsAreUnavailable() throws Exception {
        save(USER, EXPIRED);
        google.expect(requestTo(TOKEN_URL)).andRespond(withStatus(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON).body("{\"error\":\"invalid_client\"}"));
        mvc.perform(busySlots(USER)).andExpect(status().isBadGateway());
        assertThat(repository.findById(USER).orElseThrow().getAccessToken()).isEqualTo(ACCESS);
        google.verify();
        google.reset();

        String secret = properties.getClientSecret();
        properties.setClientSecret("");
        try {
            mvc.perform(busySlots(USER)).andExpect(status().isServiceUnavailable());
            assertThat(repository.findById(USER).orElseThrow().getAccessToken()).isEqualTo(ACCESS);
            google.verify();
        } finally {
            properties.setClientSecret(secret);
        }
    }

    @Test
    void returnsConflictWhenGoogleRejectsTheRefreshedTokenWithoutTryingAgain() throws Exception {
        save(USER, EXPIRED);
        expectRefresh(REFRESHED);
        google.expect(requestTo(FREEBUSY_URL)).andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + NEW_ACCESS))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        mvc.perform(busySlots(USER)).andExpect(status().isConflict());
        assertThat(repository.findById(USER).orElseThrow().getAccessToken()).isEqualTo(NEW_ACCESS);
        google.verify();
    }

    @ParameterizedTest(name = "invalid FreeBusy response {index}")
    @ValueSource(strings = {
            "{\"calendars\":{}}",
            "{\"calendars\":{\"primary\":{}}}",
            "{\"calendars\":{\"primary\":{\"busy\":[],\"errors\":[{\"reason\":\"internalError\"}]}}}",
            "{\"calendars\":{\"primary\":{\"busy\":[{\"start\":\"bad-time\",\"end\":\"2030-01-01T12:00:00Z\"}]}}}",
            "{\"calendars\":{\"primary\":{\"busy\":[{\"start\":\"2030-01-01T12:00:00Z\",\"end\":\"2030-01-01T11:00:00Z\"}]}}}",
            "{\"calendars\":{\"primary\":{\"busy\":[{\"start\":\"2030-01-01T08:00:00Z\",\"end\":\"2030-01-01T09:00:00Z\"}]}}}"
    })
    void neverReturnsEmptySuccessForMalformedResponsesOrCalendarErrors(String body) throws Exception {
        save(USER, VALID);
        expectFreeBusy(ACCESS, body);
        mvc.perform(busySlots(USER)).andExpect(status().isBadGateway());
        google.verify();
    }

    @Test
    void returnsAnUpstreamErrorForNetworkFailures() throws Exception {
        save(USER, VALID);
        google.expect(requestTo(FREEBUSY_URL)).andRespond(withException(new IOException("dummy-detail")));
        mvc.perform(busySlots(USER)).andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.message").value("Could not retrieve Google Calendar availability"));
        google.verify();
    }

    @Test
    void concurrentRequestsReuseTheRefreshedCredentials() throws Exception {
        CalendarConnection old = save(USER, EXPIRED);
        var refreshStarted = new CountDownLatch(1);
        var finishRefresh = new CountDownLatch(1);
        pauseRefresh(refreshStarted, finishRefresh);

        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> credentials.refresh(old, false).orElseThrow());
            try {
                assertThat(refreshStarted.await(5, TimeUnit.SECONDS)).isTrue();
                var second = executor.submit(() -> credentials.refresh(old, false).orElseThrow());
                awaitWaitingConnectionWrite();
                finishRefresh.countDown();
                assertThat(first.get(5, TimeUnit.SECONDS).getAccessToken()).isEqualTo(NEW_ACCESS);
                assertThat(second.get(5, TimeUnit.SECONDS).getAccessToken()).isEqualTo(NEW_ACCESS);
            } finally {
                finishRefresh.countDown();
            }
        }
        google.verify();
    }

    @Test
    void disconnectDuringRefreshStaysDisconnectedAndStaleRequestsCannotRecreateTheRow() throws Exception {
        CalendarConnection old = save(USER, EXPIRED);
        var refreshStarted = new CountDownLatch(1);
        var finishRefresh = new CountDownLatch(1);
        pauseRefresh(refreshStarted, finishRefresh);

        try (var executor = Executors.newFixedThreadPool(2)) {
            var refresh = executor.submit(() -> credentials.refresh(old, false));
            try {
                assertThat(refreshStarted.await(5, TimeUnit.SECONDS)).isTrue();
                var disconnect = executor.submit(() -> credentials.disconnect(USER));
                awaitWaitingConnectionWrite();
                finishRefresh.countDown();
                refresh.get(5, TimeUnit.SECONDS);
                disconnect.get(5, TimeUnit.SECONDS);
            } finally {
                finishRefresh.countDown();
            }
        }
        assertThat(repository.findById(USER)).isEmpty();
        assertThatThrownBy(() -> credentials.refresh(old, true))
                .isInstanceOf(CalendarRequestException.class).hasMessage("Google Calendar is not connected");
        mvc.perform(busySlots(USER)).andExpect(status().isConflict());
        google.verify();
    }

    @Test
    void reconnectWinsOverAnInFlightRefreshAndAStaleTokenRejectionDoesNotOverwriteIt() throws Exception {
        CalendarConnection old = save(USER, EXPIRED);
        var refreshStarted = new CountDownLatch(1);
        var finishRefresh = new CountDownLatch(1);
        pauseRefresh(refreshStarted, finishRefresh);
        google.expect(requestTo(TOKEN_URL)).andExpect(content().string(containsString("grant_type=authorization_code")))
                .andRespond(withSuccess("""
                        {"access_token":"reconnected-access","refresh_token":"reconnected-refresh","expires_in":3600}
                        """, MediaType.APPLICATION_JSON));
        google.expect(requestTo(USERINFO_URL))
                .andRespond(withSuccess("{\"email\":\"reconnected@example.test\"}", MediaType.APPLICATION_JSON));

        try (var executor = Executors.newFixedThreadPool(2)) {
            var refresh = executor.submit(() -> credentials.refresh(old, false));
            try {
                assertThat(refreshStarted.await(5, TimeUnit.SECONDS)).isTrue();
                var reconnect = executor.submit(() -> credentials.connect(USER, "dummy-code"));
                awaitWaitingConnectionWrite();
                finishRefresh.countDown();
                refresh.get(5, TimeUnit.SECONDS);
                assertThat(reconnect.get(5, TimeUnit.SECONDS)).isTrue();
            } finally {
                finishRefresh.countDown();
            }
        }
        assertThat(credentials.refresh(old, true).orElseThrow().getAccessToken()).isEqualTo("reconnected-access");
        assertThat(repository.findById(USER).orElseThrow().getRefreshToken()).isEqualTo("reconnected-refresh");
        google.verify();
    }

    @Test
    void disconnectWaitsForAnInFlightConnectEvenWhenThereIsNoConnectionRowYet() throws Exception {
        var exchangeStarted = new CountDownLatch(1);
        var finishExchange = new CountDownLatch(1);
        pauseTokenRequest("authorization_code", """
                {"access_token":"new-connection-access","refresh_token":"new-connection-refresh","expires_in":3600}
                """, exchangeStarted, finishExchange);
        google.expect(requestTo(USERINFO_URL))
                .andRespond(withSuccess("{\"email\":\"linked@example.test\"}", MediaType.APPLICATION_JSON));

        try (var executor = Executors.newFixedThreadPool(2)) {
            var connect = executor.submit(() -> credentials.connect(USER, "dummy-code"));
            try {
                assertThat(exchangeStarted.await(5, TimeUnit.SECONDS)).isTrue();
                var disconnect = executor.submit(() -> credentials.disconnect(USER));
                awaitWaitingConnectionWrite();
                finishExchange.countDown();
                assertThat(connect.get(5, TimeUnit.SECONDS)).isTrue();
                disconnect.get(5, TimeUnit.SECONDS);
            } finally {
                finishExchange.countDown();
            }
        }
        assertThat(repository.findById(USER)).isEmpty();
        google.verify();
    }

    private CalendarConnection save(long userId, Instant expiresAt) {
        return repository.save(new CalendarConnection(userId, "dummy@example.test", ACCESS, REFRESH, expiresAt));
    }

    private MockHttpServletRequestBuilder busySlots(long userId) {
        return request(userId).param("from", FROM).param("to", TO);
    }

    private MockHttpServletRequestBuilder request(long userId) {
        return get(PATH).contextPath("/api").header(HttpHeaders.AUTHORIZATION, tokens.bearer(userId));
    }

    private void expectFreeBusy(String accessToken, String response) {
        google.expect(requestTo(FREEBUSY_URL)).andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(content().json("""
                        {"timeMin":"2030-01-01T10:00:00Z","timeMax":"2030-01-01T16:00:00Z","items":[{"id":"primary"}]}
                        """))
                .andRespond(withSuccess(response, MediaType.APPLICATION_JSON));
    }

    private void expectRefresh(String response) {
        google.expect(requestTo(TOKEN_URL)).andExpect(method(HttpMethod.POST))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
                .andExpect(content().string(containsString("grant_type=refresh_token")))
                .andExpect(content().string(containsString("client_id=dummy-id")))
                .andExpect(content().string(containsString("client_secret=dummy-secret")))
                .andExpect(content().string(containsString("refresh_token=" + REFRESH)))
                .andRespond(withSuccess(response, MediaType.APPLICATION_JSON));
    }

    private void pauseRefresh(CountDownLatch started, CountDownLatch finish) {
        pauseTokenRequest("refresh_token", REFRESHED, started, finish);
    }

    private void pauseTokenRequest(String grantType, String body, CountDownLatch started, CountDownLatch finish) {
        google.expect(requestTo(TOKEN_URL)).andExpect(content().string(containsString("grant_type=" + grantType)))
                .andRespond(request -> {
                    started.countDown();
                    try {
                        if (!finish.await(5, TimeUnit.SECONDS)) {
                            throw new IOException("Timed out waiting to complete the test token request");
                        }
                    } catch (InterruptedException exception) {
                        Thread.currentThread().interrupt();
                        throw new IOException("Test token request interrupted", exception);
                    }
                    return withSuccess(body, MediaType.APPLICATION_JSON).createResponse(request);
                });
    }

    private void awaitWaitingConnectionWrite() {
        await().atMost(Duration.ofSeconds(3)).until(() -> Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM pg_locks
                    WHERE locktype = 'advisory' AND NOT granted
                        AND database = (SELECT oid FROM pg_database WHERE datname = current_database())
                )
                """, Boolean.class)));
    }
}
