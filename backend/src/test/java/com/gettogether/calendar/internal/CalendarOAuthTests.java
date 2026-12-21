package com.gettogether.calendar.internal;

import com.gettogether.TestJwtTokens;
import com.gettogether.TestcontainersConfiguration;
import io.jsonwebtoken.Jwts;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;
import tools.jackson.databind.json.JsonMapper;

import javax.crypto.SecretKey;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "app.google.client-id=dummy-client-id",
        "app.google.client-secret=dummy-client-secret",
        "logging.level.com.gettogether.calendar.oauth=DEBUG"
})
@ExtendWith(OutputCaptureExtension.class)
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, CalendarOAuthTests.GoogleMockConfiguration.class})
class CalendarOAuthTests {

    private static final String CONTEXT = "/api";
    private static final String CALENDAR = CONTEXT + "/calendar";
    private static final String CONNECT = CALENDAR + "/connect-url";
    private static final String CALLBACK = CALENDAR + "/oauth/callback";
    private static final String STATUS = CALENDAR + "/status";
    private static final String CONNECTION = CALENDAR + "/connection";
    private static final String FRONTEND = "http://localhost:4200";
    private static final String REDIRECT_URI = "http://localhost:8080" + CALLBACK;
    private static final String CONNECTED = FRONTEND + "/profile?calendar=connected";
    private static final String ERROR = FRONTEND + "/profile?calendar=error";
    private static final String MISSING_PERMISSIONS = FRONTEND + "/profile?calendar=missing_permissions";
    private static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final String REVOKE_URL = "https://oauth2.googleapis.com/revoke";
    private static final String USERINFO_URL = "https://openidconnect.googleapis.com/v1/userinfo";
    private static final String SCOPES = "https://www.googleapis.com/auth/calendar.freebusy "
            + "https://www.googleapis.com/auth/userinfo.email";
    private static final String CODE = "dummy-code";
    private static final long USER = 1L;
    private static final long OTHER_USER = 2L;

    @Autowired private MockMvc mvc;
    @Autowired private TestJwtTokens tokens;
    @Autowired private JsonMapper json;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private CalendarConnectionRepository repository;
    @Autowired private CalendarOAuthState states;
    @Autowired private GoogleOAuthProperties properties;
    @Autowired private MockRestServiceServer google;

    @BeforeEach
    void resetFixtures() {
        jdbc.update("DELETE FROM calendar_oauth_states");
        repository.deleteAll();
        google.reset();
    }

    @Test
    void returnsGoogleUrlAndSupportsCredentialedLocalhostRequests() throws Exception {
        mvc.perform(options(CONNECT).contextPath(CONTEXT)
                        .header(HttpHeaders.ORIGIN, FRONTEND)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization"))
                .andExpect(status().isOk())
                .andExpect(MockMvcResultMatchers.header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));
        mvc.perform(options(CONNECT).contextPath(CONTEXT)
                        .header(HttpHeaders.ORIGIN, "https://untrusted.example.test")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization"))
                .andExpect(status().isForbidden());

        var response = mvc.perform(authenticated(CONNECT, USER).header(HttpHeaders.ORIGIN, FRONTEND))
                .andExpect(status().isOk())
                .andReturn().getResponse();
        assertThat(response.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)).isEqualTo(FRONTEND);
        assertThat(response.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS)).isEqualTo("true");
        assertThat(response.getHeader(HttpHeaders.CACHE_CONTROL)).isEqualTo("no-store");
        assertThat(response.getHeader(HttpHeaders.SET_COOKIE))
                .contains("HttpOnly", "SameSite=Lax", "Max-Age=300", "Path=" + CALLBACK)
                .doesNotContain("Secure");
        String url = json.readTree(response.getContentAsString()).get("url").stringValue();
        assertThat(url).startsWith("https://accounts.google.com/o/oauth2/v2/auth?")
                .doesNotContain("dummy-client-secret");
        MultiValueMap<String, String> query = UriComponentsBuilder.fromUriString(url).build().getQueryParams();
        assertThat(query.getFirst("client_id")).isEqualTo("dummy-client-id");
        assertThat(UriUtils.decode(query.getFirst("redirect_uri"), StandardCharsets.UTF_8)).isEqualTo(REDIRECT_URI);
        assertThat(UriUtils.decode(query.getFirst("scope"), StandardCharsets.UTF_8)).isEqualTo(SCOPES);
        assertThat(query.getFirst("response_type")).isEqualTo("code");
        assertThat(query.getFirst("access_type")).isEqualTo("offline");
        assertThat(query.getFirst("prompt")).isEqualTo("consent");
        assertThat(query.getFirst("state")).isNotBlank();
    }

    @Test
    void connectsReconnectsAndDisconnectsOnlyTheAuthenticatedUsersCalendar() throws Exception {
        repository.save(new CalendarConnection(OTHER_USER, "other@example.test", "access", "refresh", Instant.now()));
        mvc.perform(authenticated(STATUS, USER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.connected").value(false))
                .andExpect(jsonPath("$.email").value(org.hamcrest.Matchers.nullValue()));

        Attempt first = begin();
        expectExchange("first@example.test");
        var callbackResponse = callback(first, CODE).andExpect(redirectedUrl(CONNECTED)).andReturn().getResponse();
        assertThat(callbackResponse.getHeader("Referrer-Policy")).isEqualTo("no-referrer");
        assertThat(callbackResponse.getHeader(HttpHeaders.SET_COOKIE)).contains("Max-Age=0");
        CalendarConnection connected = repository.findById(USER).orElseThrow();
        assertThat(connected.getGoogleEmail()).isEqualTo("first@example.test");
        assertThat(connected.getAccessToken()).isEqualTo("dummy-access");
        assertThat(connected.getRefreshToken()).isEqualTo("dummy-refresh+/=");
        assertThat(connected.getExpiresAt()).isAfter(Instant.now());
        google.verify();
        google.reset();

        Attempt second = begin();
        expectExchange("second@example.test");
        callback(second, CODE).andExpect(redirectedUrl(CONNECTED));
        google.verify();
        google.reset();
        assertThat(repository.findById(USER).orElseThrow().getConnectedAt()).isEqualTo(connected.getConnectedAt());
        assertThat(repository.count()).isEqualTo(2);
        String bearer = tokens.bearer(USER);
        mvc.perform(get(STATUS).contextPath(CONTEXT).header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(jsonPath("$").isMap())
                .andExpect(jsonPath("$.connected").value(true))
                .andExpect(jsonPath("$.email").value("second@example.test"))
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andExpect(jsonPath("$.refreshToken").doesNotExist());

        expectRevocation("dummy-refresh%2B%2F%3D", withStatus(HttpStatus.OK));
        for (int attempt = 0; attempt < 2; attempt++) {
            var result = mvc.perform(delete(CONNECTION).contextPath(CONTEXT).header(HttpHeaders.AUTHORIZATION, bearer))
                    .andExpect(status().isNoContent()).andReturn();
            assertThat(result.getResponse().getHeader(HttpHeaders.SET_COOKIE)).isNull();
        }
        google.verify();
        assertThat(repository.findById(USER)).isEmpty();
        mvc.perform(get(STATUS).contextPath(CONTEXT).header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.connected").value(false));
        mvc.perform(get("/api/users/me").contextPath(CONTEXT).header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk());
        mvc.perform(authenticated(STATUS, OTHER_USER)).andExpect(jsonPath("$.email").value("other@example.test"));
    }

    @Test
    void requiresAuthenticationExceptForTheGetCallbackAndSeparatesJwtPurposes() throws Exception {
        mvc.perform(get(CONNECT).contextPath(CONTEXT)).andExpect(status().isUnauthorized());
        mvc.perform(get(STATUS).contextPath(CONTEXT)).andExpect(status().isUnauthorized());
        mvc.perform(delete(CONNECTION).contextPath(CONTEXT)).andExpect(status().isUnauthorized());
        mvc.perform(post(CALLBACK).contextPath(CONTEXT)).andExpect(status().isUnauthorized());
        mvc.perform(get(CALLBACK).contextPath(CONTEXT)).andExpect(redirectedUrl(ERROR));

        Attempt attempt = begin();
        mvc.perform(get(STATUS).contextPath(CONTEXT).header(HttpHeaders.AUTHORIZATION, "Bearer " + attempt.state()))
                .andExpect(status().isUnauthorized());
        String bearer = tokens.bearer(USER).substring("Bearer ".length());
        callback(new Attempt(bearer, attempt.cookie()), CODE).andExpect(redirectedUrl(ERROR));
        callback(new Attempt("invalid-state", attempt.cookie()), CODE).andExpect(redirectedUrl(ERROR));
        google.verify();
    }

    @Test
    void rejectsExpiredSignedStateAndAnExpiredPendingEntry(CapturedOutput logs) throws Exception {
        Attempt attempt = begin();
        SecretKey key = (SecretKey) ReflectionTestUtils.getField(states, "signingKey");
        var claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(attempt.state()).getPayload();
        String expired = Jwts.builder().claims(claims)
                .expiration(Date.from(Instant.now().minusSeconds(1)))
                .signWith(key, Jwts.SIG.HS256).compact();
        callback(new Attempt(expired, attempt.cookie()), CODE).andExpect(redirectedUrl(ERROR));
        jdbc.update("UPDATE calendar_oauth_states SET expires_at = now() - interval '1 second'");
        callback(attempt, CODE).andExpect(redirectedUrl(ERROR));
        begin();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM calendar_oauth_states", Integer.class)).isEqualTo(1);
        google.verify();
        assertThat(logs.getAll())
                .contains("stage=STATE reason=EXPIRED_STATE", "stage=STATE reason=STATE_NOT_CONSUMED")
                .doesNotContain(expired, attempt.state(), attempt.cookie().getValue(), CODE);
    }

    @Test
    void requiresTheOriginalBrowserAndRejectsCallbackReplay(CapturedOutput logs) throws Exception {
        Attempt attempt = begin();
        mvc.perform(get(CALLBACK).contextPath(CONTEXT).param("state", attempt.state()).param("code", CODE))
                .andExpect(redirectedUrl(ERROR));
        Cookie wrong = new Cookie(attempt.cookie().getName(), UUID.randomUUID().toString());
        callback(new Attempt(attempt.state(), wrong), CODE).andExpect(redirectedUrl(ERROR));
        expectExchange("first@example.test");
        callback(attempt, CODE).andExpect(redirectedUrl(CONNECTED));
        callback(attempt, CODE).andExpect(redirectedUrl(ERROR));
        google.verify();
        assertThat(logs.getAll()).contains("stage=STATE reason=MISSING_BROWSER_COOKIE",
                "stage=STATE reason=STATE_NOT_CONSUMED", "stage=PERSISTENCE reason=CONNECTED")
                .doesNotContain(attempt.state(), attempt.cookie().getValue(), wrong.getValue(),
                        "dummy-access", "dummy-refresh", "first@example.test");
    }

    @Test
    void onlyOneConcurrentRequestCanConsumeTheSameState() throws Exception {
        Attempt attempt = begin();
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Callable<Optional<Long>> consume = () -> {
                start.await();
                return states.consume(attempt.state(), attempt.cookie().getValue());
            };
            var first = executor.submit(consume);
            var second = executor.submit(consume);
            start.countDown();

            assertThat(List.of(first.get(5, TimeUnit.SECONDS), second.get(5, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(Optional.of(USER), Optional.empty());
        }
    }

    @Test
    void consentDenialConsumesStateWithoutCallingGoogle(CapturedOutput logs) throws Exception {
        Attempt attempt = begin();
        mvc.perform(get(CALLBACK).contextPath(CONTEXT).param("state", attempt.state())
                        .param("error", "access_denied").param("error_description", "dummy-provider-error")
                        .param("code", CODE).cookie(attempt.cookie()))
                .andExpect(redirectedUrl(ERROR));
        callback(attempt, CODE).andExpect(redirectedUrl(ERROR));
        assertThat(repository.findById(USER)).isEmpty();
        google.verify();
        assertThat(logs.getAll()).contains("stage=CALLBACK reason=CONSENT_DENIED")
                .doesNotContain("dummy-provider-error", CODE);
    }

    @Test
    void missingCredentialsLeaveStatusAndExistingConnectionsUsable() throws Exception {
        Attempt attempt = begin();
        repository.save(new CalendarConnection(USER, "existing@example.test", "access", "refresh", Instant.now()));
        String original = properties.getClientSecret();
        properties.setClientSecret("");
        try {
            mvc.perform(authenticated(CONNECT, USER)).andExpect(status().isServiceUnavailable());
            callback(attempt, CODE).andExpect(redirectedUrl(ERROR));
            mvc.perform(authenticated(STATUS, USER)).andExpect(jsonPath("$.email").value("existing@example.test"));
            expectRevocation("refresh", withStatus(HttpStatus.OK));
            mvc.perform(delete(CONNECTION).contextPath(CONTEXT).header(HttpHeaders.AUTHORIZATION, tokens.bearer(USER)))
                    .andExpect(status().isNoContent());
            google.verify();
        } finally {
            properties.setClientSecret(original);
        }
    }

    @ParameterizedTest
    @MethodSource("revocationFailures")
    void disconnectsLocallyWhenRevocationFails(ResponseCreator response, String reason, CapturedOutput logs)
            throws Exception {
        repository.save(new CalendarConnection(USER, "existing@example.test", "dummy-access", "dummy-refresh",
                Instant.now()));
        expectRevocation("dummy-refresh", response);

        mvc.perform(delete(CONNECTION).contextPath(CONTEXT).header(HttpHeaders.AUTHORIZATION, tokens.bearer(USER)))
                .andExpect(status().isNoContent());

        assertThat(repository.findById(USER)).isEmpty();
        google.verify();
        assertThat(logs.getAll()).contains("stage=REVOKE reason=" + reason)
                .doesNotContain("dummy-provider-error", "dummy-failure-detail", "dummy-access", "dummy-refresh",
                        "dummy-client-id", "dummy-client-secret");
    }

    private static Stream<Arguments> revocationFailures() {
        return Stream.of(
                Arguments.of(withStatus(HttpStatus.BAD_REQUEST).body("dummy-provider-error"), "HTTP_ERROR status=400"),
                Arguments.of(withException(new IOException("dummy-failure-detail")), "TRANSPORT_ERROR"));
    }

    @Test
    void acceptsFreshConsentAfterPartialGrantAndRepeatedImmediateDisconnects() throws Exception {
        google.expect(requestTo(TOKEN_URL)).andRespond(withSuccess("""
                {"access_token":"dummy-access","refresh_token":"dummy-refresh","expires_in":3600,"scope":"email"}
                """, MediaType.APPLICATION_JSON));
        callback(begin(), CODE).andExpect(redirectedUrl(MISSING_PERMISSIONS));
        assertThat(repository.findById(USER)).isEmpty();
        google.verify();
        google.reset();

        expectExchange("calendar@example.test");
        callback(begin(), CODE).andExpect(redirectedUrl(CONNECTED));
        google.verify();

        for (int cycle = 0; cycle < 2; cycle++) {
            google.reset();
            expectRevocation("dummy-refresh%2B%2F%3D", withStatus(HttpStatus.OK));
            expectExchange("calendar@example.test");
            mvc.perform(delete(CONNECTION).contextPath(CONTEXT)
                            .header(HttpHeaders.AUTHORIZATION, tokens.bearer(USER)))
                    .andExpect(status().isNoContent());
            assertThat(repository.findById(USER)).isEmpty();
            callback(begin(), CODE).andExpect(redirectedUrl(CONNECTED));
            assertThat(repository.findById(USER)).isPresent();
            google.verify();
        }
    }

    @ParameterizedTest(name = "invalid token response {index}")
    @MethodSource("invalidTokenResponses")
    void rejectsInvalidTokenResponsesWithoutOverwritingAnExistingConnection(String body, String reason, String redirect,
                                                                              CapturedOutput logs) throws Exception {
        repository.save(new CalendarConnection(USER, "existing@example.test", "access", "refresh", Instant.now()));
        Attempt attempt = begin();
        google.expect(requestTo(TOKEN_URL)).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
        callback(attempt, CODE).andExpect(redirectedUrl(redirect));
        assertThat(repository.findById(USER).orElseThrow().getGoogleEmail()).isEqualTo("existing@example.test");
        google.verify();
        assertThat(logs.getAll()).contains("stage=TOKEN reason=" + reason)
                .doesNotContain(body, "dummy-access", "dummy-refresh", CODE, "dummy-client-secret");
    }

    private static Stream<Arguments> invalidTokenResponses() {
        return Stream.of(
                Arguments.of("""
                        {"access_token":"dummy-access","expires_in":3600}
                        """, "MISSING_REFRESH_TOKEN", ERROR),
                Arguments.of("""
                        {"access_token":"dummy-access","refresh_token":"dummy-refresh","expires_in":3600,"scope":"email"}
                        """, "REQUIRED_SCOPE_MISSING", MISSING_PERMISSIONS),
                Arguments.of("dummy-malformed-provider-body", "INVALID_RESPONSE", ERROR));
    }

    @Test
    void sanitizesTokenEndpointFailuresAndRejectsReplayAfterFailure(CapturedOutput logs) throws Exception {
        Attempt attempt = begin();
        google.expect(requestTo(TOKEN_URL)).andRespond(withStatus(HttpStatus.BAD_REQUEST)
                .body("dummy-provider-error").contentType(MediaType.TEXT_PLAIN));
        var response = callback(attempt, CODE).andExpect(redirectedUrl(ERROR)).andReturn().getResponse();
        assertThat(response.getContentAsString()).isEmpty();
        callback(attempt, CODE).andExpect(redirectedUrl(ERROR));
        assertThat(repository.findById(USER)).isEmpty();
        google.verify();
        assertThat(logs.getAll()).contains("stage=TOKEN reason=HTTP_ERROR status=400",
                        "stage=STATE reason=STATE_NOT_CONSUMED")
                .doesNotContain(attempt.state(), attempt.cookie().getValue(), CODE,
                        "dummy-provider-error", "dummy-client-secret");
    }

    @Test
    void redirectsOnUserInfoFailureWithoutPersistingTokens(CapturedOutput logs) throws Exception {
        Attempt attempt = begin();
        expectTokens();
        google.expect(requestTo(USERINFO_URL))
                .andRespond(withStatus(HttpStatus.BAD_GATEWAY).body("dummy-provider-error"));
        callback(attempt, CODE).andExpect(redirectedUrl(ERROR));
        assertThat(repository.findById(USER)).isEmpty();
        google.verify();
        assertThat(logs.getAll()).contains("stage=USERINFO reason=HTTP_ERROR status=502")
                .doesNotContain("dummy-access", "dummy-refresh", "dummy-provider-error");
    }

    @Test
    void distinguishesUserInfoTransportFailureFromMissingEmail(CapturedOutput logs) throws Exception {
        Attempt first = begin();
        expectTokens();
        google.expect(requestTo(USERINFO_URL)).andRespond(withException(new IOException("dummy-failure-detail")));
        callback(first, CODE).andExpect(redirectedUrl(ERROR));
        google.verify();
        google.reset();

        Attempt second = begin();
        expectTokens();
        google.expect(requestTo(USERINFO_URL)).andRespond(withSuccess("""
                {"sub":"dummy-provider-subject"}
                """, MediaType.APPLICATION_JSON));
        callback(second, CODE).andExpect(redirectedUrl(ERROR));
        assertThat(repository.findById(USER)).isEmpty();
        google.verify();
        assertThat(logs.getAll()).contains("stage=USERINFO reason=TRANSPORT_ERROR",
                        "stage=USERINFO reason=MISSING_EMAIL")
                .doesNotContain("dummy-failure-detail", "dummy-provider-subject", "dummy-access", "dummy-refresh");
    }

    private Attempt begin() throws Exception {
        var response = mvc.perform(authenticated(CONNECT, USER)).andExpect(status().isOk()).andReturn().getResponse();
        String url = json.readTree(response.getContentAsString()).get("url").stringValue();
        String state = UriComponentsBuilder.fromUriString(url).build().getQueryParams().getFirst("state");
        return new Attempt(state, response.getCookie("calendar_oauth_browser"));
    }

    private ResultActions callback(Attempt attempt, String code) throws Exception {
        return mvc.perform(get(CALLBACK).contextPath(CONTEXT).param("state", attempt.state())
                .param("code", code).cookie(attempt.cookie()));
    }

    private MockHttpServletRequestBuilder authenticated(String path, long userId) {
        return get(path).contextPath(CONTEXT).header(HttpHeaders.AUTHORIZATION, tokens.bearer(userId));
    }

    private void expectExchange(String email) {
        expectTokens();
        google.expect(requestTo(USERINFO_URL))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer dummy-access"))
                .andRespond(withSuccess("{\"email\":\"" + email + "\"}", MediaType.APPLICATION_JSON));
    }

    private void expectRevocation(String encodedToken, ResponseCreator response) {
        google.expect(requestTo(REVOKE_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
                .andExpect(content().string("token=" + encodedToken))
                .andRespond(response);
    }

    private void expectTokens() {
        google.expect(requestTo(TOKEN_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
                .andExpect(content().string(containsString("grant_type=authorization_code")))
                .andExpect(content().string(containsString("client_id=dummy-client-id")))
                .andExpect(content().string(containsString("client_secret=dummy-client-secret")))
                .andExpect(content().string(containsString("code=" + CODE)))
                .andExpect(content().string(containsString("redirect_uri=http%3A%2F%2Flocalhost%3A8080%2Fapi%2Fcalendar%2Foauth%2Fcallback")))
                .andRespond(withSuccess("""
                        {"access_token":"dummy-access","refresh_token":"dummy-refresh+/=","expires_in":3600,"scope":"%s"}
                        """.formatted(SCOPES), MediaType.APPLICATION_JSON));
    }

    private record Attempt(String state, Cookie cookie) {
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class GoogleMockConfiguration {

        @Bean
        RestClient.Builder mockGoogleBuilder() {
            return RestClient.builder();
        }

        @Bean
        MockRestServiceServer googleServer(RestClient.Builder mockGoogleBuilder) {
            return MockRestServiceServer.bindTo(mockGoogleBuilder).build();
        }

        @Bean
        @Primary
        RestClient mockGoogleClient(RestClient.Builder mockGoogleBuilder, MockRestServiceServer googleServer) {
            return mockGoogleBuilder.build();
        }
    }
}
