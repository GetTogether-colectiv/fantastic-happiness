package com.gettogether.calendar.internal;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.gettogether.calendar.BusySlot;
import com.gettogether.calendar.CalendarAvailabilityException;
import com.gettogether.calendar.internal.CalendarOAuthDiagnostics.Stage;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import static com.gettogether.calendar.CalendarAvailabilityException.Reason.UPSTREAM_FAILURE;
import static com.gettogether.calendar.internal.CalendarOAuthDiagnostics.Reason.*;
import static com.gettogether.calendar.internal.CalendarOAuthDiagnostics.Stage.FREEBUSY;
import static com.gettogether.calendar.internal.CalendarOAuthDiagnostics.Stage.REFRESH;
import static com.gettogether.calendar.internal.CalendarOAuthDiagnostics.Stage.REVOKE;
import static com.gettogether.calendar.internal.CalendarOAuthDiagnostics.Stage.TOKEN;
import static com.gettogether.calendar.internal.CalendarOAuthDiagnostics.Stage.USERINFO;
import static com.gettogether.calendar.internal.CalendarOAuthDiagnostics.availability;
import static com.gettogether.calendar.internal.CalendarOAuthDiagnostics.availabilityHttpError;
import static com.gettogether.calendar.internal.CalendarOAuthDiagnostics.record;
import static com.gettogether.calendar.internal.CalendarOAuthDiagnostics.recordHttpError;

@Component
class GoogleCalendarClient {

    private static final String FREEBUSY_SCOPE = "https://www.googleapis.com/auth/calendar.freebusy";
    private static final String EMAIL_SCOPE = "https://www.googleapis.com/auth/userinfo.email";
    private static final String AUTHORIZE_URL = "https://accounts.google.com/o/oauth2/v2/auth";
    private static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final String REVOKE_URL = "https://oauth2.googleapis.com/revoke";
    private static final String USERINFO_URL = "https://openidconnect.googleapis.com/v1/userinfo";
    private static final String FREEBUSY_URL = "https://www.googleapis.com/calendar/v3/freeBusy";

    private final GoogleOAuthProperties properties;
    private final RestClient restClient;
    private final CalendarTime time;

    GoogleCalendarClient(GoogleOAuthProperties properties, RestClient googleCalendarRestClient, CalendarTime time) {
        this.properties = properties;
        this.restClient = googleCalendarRestClient;
        this.time = time;
    }

    URI authorizationUrl(String state) {
        return UriComponentsBuilder.fromUriString(AUTHORIZE_URL)
                .queryParam("client_id", "{clientId}")
                .queryParam("redirect_uri", "{redirectUri}")
                .queryParam("response_type", "code")
                .queryParam("scope", "{scope}")
                .queryParam("access_type", "offline")
                .queryParam("prompt", "consent")
                .queryParam("state", "{state}")
                .encode()
                .buildAndExpand(properties.getClientId(), properties.getRedirectUri().toString(),
                        FREEBUSY_SCOPE + " " + EMAIL_SCOPE, state)
                .toUri();
    }

    Optional<CalendarConnection> exchange(long userId, String code) {
        var form = new LinkedMultiValueMap<String, String>();
        form.add("grant_type", "authorization_code");
        form.add("client_id", properties.getClientId());
        form.add("client_secret", properties.getClientSecret());
        form.add("redirect_uri", properties.getRedirectUri().toString());
        form.add("code", code);

        Optional<TokenResponse> response = readResponse(TOKEN, TokenResponse.class,
                () -> restClient.post().uri(TOKEN_URL)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .body(form)
                        .retrieve());
        if (response.isEmpty()) {
            return Optional.empty();
        }
        TokenResponse tokens = response.get();
        if (!StringUtils.hasText(tokens.accessToken())) {
            record(TOKEN, MISSING_ACCESS_TOKEN);
            return Optional.empty();
        }
        if (!StringUtils.hasText(tokens.refreshToken())) {
            record(TOKEN, MISSING_REFRESH_TOKEN);
            return Optional.empty();
        }
        if (tokens.expiresIn() == null || tokens.expiresIn() <= 0) {
            record(TOKEN, INVALID_EXPIRY);
            return Optional.empty();
        }
        if (!tokens.hasRequiredScopes()) {
            record(TOKEN, REQUIRED_SCOPE_MISSING);
            throw new MissingPermissionsException();
        }
        Instant expiresAt = time.now().plusSeconds(tokens.expiresIn());

        Optional<EmailResponse> account = readResponse(USERINFO, EmailResponse.class,
                () -> restClient.get().uri(USERINFO_URL)
                        .headers(headers -> headers.setBearerAuth(tokens.accessToken()))
                        .retrieve());
        if (account.isEmpty()) {
            return Optional.empty();
        }
        String email = account.get().email();
        if (!StringUtils.hasText(email)) {
            record(USERINFO, MISSING_EMAIL);
            return Optional.empty();
        }
        if (email.length() > 255) {
            record(USERINFO, INVALID_EMAIL);
            return Optional.empty();
        }
        return Optional.of(new CalendarConnection(userId, email, tokens.accessToken(), tokens.refreshToken(),
                expiresAt));
    }

    void revoke(String refreshToken) {
        var form = new LinkedMultiValueMap<String, String>() {
            @Override
            public String toString() {
                return "Google token revocation form";
            }
        };
        form.add("token", refreshToken);

        try {
            restClient.post().uri(REVOKE_URL)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .exchange((ignored, response) -> {
                        var status = response.getStatusCode();
                        if (!status.is2xxSuccessful()) {
                            recordHttpError(REVOKE, status.value());
                        }
                        return null;
                    });
        } catch (ResourceAccessException exception) {
            record(REVOKE, TRANSPORT_ERROR);
        } catch (RestClientException exception) {
            record(REVOKE, INVALID_RESPONSE);
        } catch (IllegalArgumentException exception) {
            record(REVOKE, INVALID_REQUEST);
        }
    }

    void refresh(CalendarConnection connection) {
        var form = new LinkedMultiValueMap<String, String>() {
            @Override
            public String toString() {
                return "Google token refresh form";
            }
        };
        form.add("grant_type", "refresh_token");
        form.add("client_id", properties.getClientId());
        form.add("client_secret", properties.getClientSecret());
        form.add("refresh_token", connection.getRefreshToken());
        TokenResponse tokens = readAvailabilityResponse(REFRESH, TokenResponse.class,
                () -> restClient.post().uri(TOKEN_URL)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .body(form));
        if (!StringUtils.hasText(tokens.accessToken())) {
            availability(REFRESH, MISSING_ACCESS_TOKEN);
            throw new CalendarAvailabilityException(UPSTREAM_FAILURE);
        }
        if (tokens.expiresIn() == null || tokens.expiresIn() <= 0) {
            availability(REFRESH, INVALID_EXPIRY);
            throw new CalendarAvailabilityException(UPSTREAM_FAILURE);
        }
        if (tokens.refreshToken() != null && !StringUtils.hasText(tokens.refreshToken())) {
            availability(REFRESH, MISSING_REFRESH_TOKEN);
            throw new CalendarAvailabilityException(UPSTREAM_FAILURE);
        }
        connection.refreshCredentials(tokens.accessToken(), tokens.refreshToken(),
                time.now().plusSeconds(tokens.expiresIn()));
    }

    List<BusySlot> freeBusy(String accessToken, Instant from, Instant to) {
        Map<String, Object> request = Map.of("timeMin", from.toString(), "timeMax", to.toString(),
                "items", List.of(Map.of("id", "primary")));
        FreeBusyResponse response = readAvailabilityResponse(FREEBUSY, FreeBusyResponse.class,
                () -> restClient.post().uri(FREEBUSY_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .headers(headers -> headers.setBearerAuth(accessToken))
                        .body(request));
        if (response.calendars() == null || response.calendars().size() != 1) {
            availability(FREEBUSY, INVALID_RESPONSE);
            throw new CalendarAvailabilityException(UPSTREAM_FAILURE);
        }
        // Google can return the calendar's actual ID as the key for the primary alias.
        CalendarAvailability calendar = response.calendars().values().iterator().next();
        if (calendar != null && calendar.errors() != null && !calendar.errors().isEmpty()) {
            availability(FREEBUSY, CALENDAR_ERROR);
            throw new CalendarAvailabilityException(UPSTREAM_FAILURE);
        }
        if (calendar == null || calendar.busy() == null) {
            availability(FREEBUSY, INVALID_RESPONSE);
            throw new CalendarAvailabilityException(UPSTREAM_FAILURE);
        }

        List<BusySlot> busy = new ArrayList<>();
        for (BusySlot slot : calendar.busy()) {
            if (slot == null || slot.start() == null || slot.end() == null || !slot.start().isBefore(slot.end())
                    || !slot.end().isAfter(from) || !slot.start().isBefore(to)) {
                availability(FREEBUSY, INVALID_RESPONSE);
                throw new CalendarAvailabilityException(UPSTREAM_FAILURE);
            }
            Instant start = slot.start().isBefore(from) ? from : slot.start();
            Instant end = slot.end().isAfter(to) ? to : slot.end();
            busy.add(new BusySlot(start, end));
        }
        busy.sort(Comparator.comparing(BusySlot::start).thenComparing(BusySlot::end));
        return busy;
    }

    private <T> T readAvailabilityResponse(Stage stage, Class<T> bodyType,
                                           Supplier<RestClient.RequestHeadersSpec<?>> request) {
        try {
            return request.get().exchange((ignored, response) -> {
                int status = response.getStatusCode().value();
                if (!response.getStatusCode().is2xxSuccessful()) {
                    availabilityHttpError(stage, status);
                    if (stage == FREEBUSY && status == 401) {
                        throw new AccessTokenRejectedException();
                    }
                    if (stage == REFRESH && status == 400) {
                        RefreshError error = response.bodyTo(RefreshError.class);
                        if (error != null && "invalid_grant".equals(error.error())) {
                            throw new InvalidGrantException();
                        }
                    }
                    throw new CalendarAvailabilityException(UPSTREAM_FAILURE);
                }
                T body = response.bodyTo(bodyType);
                if (body == null) {
                    availability(stage, EMPTY_RESPONSE);
                    throw new CalendarAvailabilityException(UPSTREAM_FAILURE);
                }
                return body;
            });
        } catch (ResourceAccessException exception) {
            availability(stage, TRANSPORT_ERROR);
        } catch (RestClientException exception) {
            availability(stage, INVALID_RESPONSE);
        } catch (IllegalArgumentException exception) {
            availability(stage, INVALID_REQUEST);
        }
        throw new CalendarAvailabilityException(UPSTREAM_FAILURE);
    }

    static final class MissingPermissionsException extends RuntimeException {
    }

    static final class AccessTokenRejectedException extends RuntimeException {
    }

    static final class InvalidGrantException extends RuntimeException {
    }

    private record RefreshError(String error) {
    }

    private record FreeBusyResponse(Map<String, CalendarAvailability> calendars) {
    }

    private record CalendarAvailability(List<BusySlot> busy, List<?> errors) {
    }

    private <T> Optional<T> readResponse(Stage stage, Class<T> bodyType,
                                         Supplier<RestClient.ResponseSpec> request) {
        try {
            T body = request.get()
                    .onStatus(status -> !status.is2xxSuccessful(), (ignored, response) -> {
                        throw new ProviderHttpException(response.getStatusCode().value());
                    })
                    .body(bodyType);
            if (body != null) {
                return Optional.of(body);
            }
            record(stage, EMPTY_RESPONSE);
        } catch (ProviderHttpException exception) {
            recordHttpError(stage, exception.status);
        } catch (ResourceAccessException exception) {
            record(stage, TRANSPORT_ERROR);
        } catch (RestClientException exception) {
            record(stage, INVALID_RESPONSE);
        } catch (IllegalArgumentException exception) {
            record(stage, INVALID_REQUEST);
        }
        return Optional.empty();
    }

    private static final class ProviderHttpException extends RestClientException {

        private final int status;

        private ProviderHttpException(int status) {
            super("Google Calendar OAuth request failed");
            this.status = status;
        }
    }

    private record TokenResponse(
            @JsonProperty("access_token") String accessToken,
            @JsonProperty("refresh_token") String refreshToken,
            @JsonProperty("expires_in") Integer expiresIn,
            String scope) {

        boolean hasRequiredScopes() {
            if (scope == null) {
                return true;
            }
            List<String> granted = Arrays.asList(scope.strip().split("\\s+"));
            return granted.contains(FREEBUSY_SCOPE) && (granted.contains(EMAIL_SCOPE) || granted.contains("email"));
        }

        @Override
        public String toString() {
            return "TokenResponse";
        }
    }

    private record EmailResponse(String email) {
    }

    @Configuration(proxyBeanMethods = false)
    static class ClientConfiguration {

        @Bean
        RestClient googleCalendarRestClient() {
            HttpClient httpClient = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .build();
            var requestFactory = new JdkClientHttpRequestFactory(httpClient);
            requestFactory.setReadTimeout(Duration.ofSeconds(10));
            return RestClient.builder()
                    .requestFactory(requestFactory)
                    .build();
        }
    }
}
