package com.gettogether.calendar.internal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class CalendarOAuthDiagnostics {

    private static final Logger LOG = LoggerFactory.getLogger("com.gettogether.calendar.oauth");

    enum Stage {
        CALLBACK, STATE, TOKEN, USERINFO, PERSISTENCE
    }

    enum Reason {
        MISSING_BROWSER_COOKIE, INVALID_BROWSER_COOKIE, MISSING_STATE, EXPIRED_STATE, INVALID_STATE,
        STATE_NOT_CONSUMED, STATE_STORE_FAILED, CONSENT_DENIED, PROVIDER_CALLBACK_ERROR, MISSING_CODE,
        CREDENTIALS_UNAVAILABLE, USER_LOOKUP_FAILED, USER_NOT_FOUND, TRANSPORT_ERROR, INVALID_REQUEST,
        INVALID_RESPONSE, EMPTY_RESPONSE,
        MISSING_ACCESS_TOKEN, MISSING_REFRESH_TOKEN, INVALID_EXPIRY, REQUIRED_SCOPE_MISSING,
        MISSING_EMAIL, INVALID_EMAIL, CONNECTION_SAVE_FAILED, CONNECTED
    }

    private CalendarOAuthDiagnostics() {
    }

    static void record(Stage stage, Reason reason) {
        LOG.debug("Calendar OAuth callback stage={} reason={}", stage, reason);
    }

    static void recordHttpError(Stage stage, int status) {
        LOG.debug("Calendar OAuth callback stage={} reason=HTTP_ERROR status={}", stage, status);
    }
}
