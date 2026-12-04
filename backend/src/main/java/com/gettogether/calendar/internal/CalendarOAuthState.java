package com.gettogether.calendar.internal;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

import static com.gettogether.calendar.internal.CalendarOAuthDiagnostics.Reason.*;
import static com.gettogether.calendar.internal.CalendarOAuthDiagnostics.Stage.STATE;
import static com.gettogether.calendar.internal.CalendarOAuthDiagnostics.record;

@Service
class CalendarOAuthState {

    static final Duration LIFETIME = Duration.ofMinutes(5);
    private static final String AUDIENCE = "calendar-oauth";
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final JdbcTemplate jdbc;
    private final SecretKey signingKey;
    private final JwtParser parser;

    CalendarOAuthState(JdbcTemplate jdbc, @Value("${app.jwt.secret}") String appSecret) {
        this.jdbc = jdbc;
        this.signingKey = deriveSigningKey(appSecret);
        this.parser = Jwts.parser()
                .verifyWith(signingKey)
                .sig().clear().add(Jwts.SIG.HS256).and()
                .requireAudience(AUDIENCE)
                .build();
    }

    String issue(long userId, UUID browserVerifier) {
        UUID id = UUID.randomUUID();
        Instant expiresAt = Instant.now().truncatedTo(ChronoUnit.SECONDS).plus(LIFETIME);
        String state = Jwts.builder()
                .id(id.toString())
                .subject(Long.toString(userId))
                .audience().add(AUDIENCE).and()
                .expiration(Date.from(expiresAt))
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();

        jdbc.update("DELETE FROM calendar_oauth_states WHERE expires_at <= now()");
        jdbc.update("INSERT INTO calendar_oauth_states (id, browser_verifier, expires_at) VALUES (?, ?, ?)",
                id, browserVerifier, Timestamp.from(expiresAt));
        return state;
    }

    Optional<Long> consume(String state, String browserVerifier) {
        if (state == null) {
            record(STATE, MISSING_STATE);
            return Optional.empty();
        }
        if (browserVerifier == null) {
            record(STATE, MISSING_BROWSER_COOKIE);
            return Optional.empty();
        }

        long userId;
        UUID id;
        try {
            Claims claims = parser.parseSignedClaims(state).getPayload();
            if (claims.getExpiration() == null || claims.getId() == null) {
                record(STATE, INVALID_STATE);
                return Optional.empty();
            }
            userId = Long.parseLong(claims.getSubject());
            id = UUID.fromString(claims.getId());
        } catch (ExpiredJwtException exception) {
            record(STATE, EXPIRED_STATE);
            return Optional.empty();
        } catch (JwtException | IllegalArgumentException exception) {
            record(STATE, INVALID_STATE);
            return Optional.empty();
        }

        UUID verifier;
        try {
            verifier = UUID.fromString(browserVerifier);
        } catch (IllegalArgumentException exception) {
            record(STATE, INVALID_BROWSER_COOKIE);
            return Optional.empty();
        }

        try {
            int consumed = jdbc.update("""
                    DELETE FROM calendar_oauth_states
                    WHERE id = ? AND browser_verifier = ? AND expires_at > now()
                    """, id, verifier);
            if (consumed == 1) {
                return Optional.of(userId);
            }
            record(STATE, STATE_NOT_CONSUMED);
        } catch (DataAccessException exception) {
            record(STATE, STATE_STORE_FAILED);
        }
        return Optional.empty();
    }

    private static SecretKey deriveSigningKey(String appSecret) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(Base64.getDecoder().decode(appSecret), HMAC_ALGORITHM));
            byte[] key = mac.doFinal("gettogether/calendar/oauth-state/v1".getBytes(StandardCharsets.UTF_8));
            return new SecretKeySpec(key, HMAC_ALGORITHM);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Could not initialize Calendar OAuth signing", exception);
        }
    }
}
