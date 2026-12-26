package com.gettogether.calendar.internal;

import com.gettogether.calendar.BusySlot;
import com.gettogether.calendar.CalendarAvailabilityException;
import com.gettogether.calendar.CalendarService;
import com.gettogether.shared.ErrorResponse;
import com.gettogether.users.CurrentUserProvider;
import com.gettogether.users.UsersApi;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DataAccessException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.TransactionException;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.WebUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.gettogether.calendar.internal.CalendarOAuthDiagnostics.Reason.*;
import static com.gettogether.calendar.internal.CalendarOAuthDiagnostics.Stage.CALLBACK;
import static com.gettogether.calendar.internal.CalendarOAuthDiagnostics.Stage.PERSISTENCE;
import static com.gettogether.calendar.internal.CalendarOAuthDiagnostics.record;

@RestController
@RequestMapping("/calendar")
class CalendarConnectionController {

    private static final String CALLBACK_PATH = "/oauth/callback";
    private static final String BROWSER_COOKIE = "calendar_oauth_browser";

    private final CurrentUserProvider currentUser;
    private final UsersApi users;
    private final CalendarConnectionRepository connections;
    private final GoogleOAuthProperties properties;
    private final CalendarOAuthState states;
    private final GoogleCalendarClient google;
    private final CalendarCredentials credentials;
    private final CalendarService calendar;

    CalendarConnectionController(CurrentUserProvider currentUser, UsersApi users,
                                 CalendarConnectionRepository connections, GoogleOAuthProperties properties,
                                 CalendarOAuthState states, GoogleCalendarClient google,
                                 CalendarCredentials credentials, CalendarService calendar) {
        this.currentUser = currentUser;
        this.users = users;
        this.connections = connections;
        this.properties = properties;
        this.states = states;
        this.google = google;
        this.credentials = credentials;
        this.calendar = calendar;
    }

    @GetMapping("/connect-url")
    ResponseEntity<?> connectUrl(HttpServletRequest request) {
        if (!properties.isConfigured()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .cacheControl(CacheControl.noStore())
                    .body(new ErrorResponse(HttpStatus.SERVICE_UNAVAILABLE.value(), "Google Calendar is unavailable"));
        }

        UUID verifier = UUID.randomUUID();
        String state = states.issue(currentUser.currentUserId(), verifier);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, browserCookie(request, verifier.toString(), CalendarOAuthState.LIFETIME))
                .body(new ConnectUrl(google.authorizationUrl(state).toString()));
    }

    @GetMapping(CALLBACK_PATH)
    ResponseEntity<Void> callback(HttpServletRequest request) {
        Cookie verifier = WebUtils.getCookie(request, BROWSER_COOKIE);
        Optional<Long> user = states.consume(request.getParameter("state"),
                verifier == null ? null : verifier.getValue());
        String path;
        try {
            boolean connected = user.isPresent() && completeConnection(user.get(), request);
            path = connected ? "/profile?calendar=connected" : "/profile?calendar=error";
        } catch (GoogleCalendarClient.MissingPermissionsException exception) {
            path = "/profile?calendar=missing_permissions";
        }
        var response = ResponseEntity.status(HttpStatus.FOUND)
                .location(properties.getFrontendOrigin().resolve(path))
                .cacheControl(CacheControl.noStore())
                .header("Referrer-Policy", "no-referrer");
        if (user.isPresent()) {
            response.header(HttpHeaders.SET_COOKIE, browserCookie(request, "", Duration.ZERO));
        }
        return response.build();
    }

    private boolean completeConnection(long userId, HttpServletRequest request) {
        String error = request.getParameter("error");
        if (error != null) {
            record(CALLBACK, "access_denied".equals(error) ? CONSENT_DENIED : PROVIDER_CALLBACK_ERROR);
            return false;
        }
        String code = request.getParameter("code");
        if (!StringUtils.hasText(code)) {
            record(CALLBACK, MISSING_CODE);
            return false;
        }
        if (!properties.isConfigured()) {
            record(CALLBACK, CREDENTIALS_UNAVAILABLE);
            return false;
        }
        try {
            if (!users.exists(userId)) {
                record(CALLBACK, USER_NOT_FOUND);
                return false;
            }
        } catch (DataAccessException exception) {
            record(CALLBACK, USER_LOOKUP_FAILED);
            return false;
        }
        try {
            if (!credentials.connect(userId, code)) {
                return false;
            }
        } catch (DataAccessException | TransactionException exception) {
            record(PERSISTENCE, CONNECTION_SAVE_FAILED);
            return false;
        }
        record(PERSISTENCE, CONNECTED);
        return true;
    }

    @GetMapping("/status")
    ResponseEntity<ConnectionStatus> status() {
        ConnectionStatus status = connections.findById(currentUser.currentUserId())
                .map(connection -> new ConnectionStatus(true, connection.getGoogleEmail()))
                .orElseGet(() -> new ConnectionStatus(false, null));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(status);
    }

    @DeleteMapping("/connection")
    ResponseEntity<Void> disconnect() {
        credentials.disconnect(currentUser.currentUserId());
        return ResponseEntity.noContent().build();
    }

    @GetMapping({"/busy", "/busy-slots"})
    ResponseEntity<List<BusySlot>> busySlots(@RequestParam Instant from, @RequestParam Instant to) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(calendar.busySlots(currentUser.currentUserId(), from, to));
    }

    @ExceptionHandler(CalendarAvailabilityException.class)
    ResponseEntity<ErrorResponse> calendarRequestFailed(CalendarAvailabilityException exception) {
        HttpStatus status = switch (exception.reason()) {
            case DISCONNECTED, RECONNECT_REQUIRED, CONNECTION_CHANGED -> HttpStatus.CONFLICT;
            case UPSTREAM_FAILURE -> HttpStatus.BAD_GATEWAY;
            case GOOGLE_UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
            case STORAGE_FAILURE -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore())
                .body(new ErrorResponse(status.value(), exception.getMessage()));
    }

    private String browserCookie(HttpServletRequest request, String value, Duration maxAge) {
        return ResponseCookie.from(BROWSER_COOKIE, value)
                .httpOnly(true)
                .secure("https".equalsIgnoreCase(properties.getRedirectUri().getScheme()))
                .sameSite("Lax")
                .path(request.getContextPath() + "/calendar" + CALLBACK_PATH)
                .maxAge(maxAge)
                .build().toString();
    }

    private record ConnectUrl(String url) {

        @Override
        public String toString() {
            return "ConnectUrl";
        }
    }

    private record ConnectionStatus(boolean connected, String email) {
    }
}
