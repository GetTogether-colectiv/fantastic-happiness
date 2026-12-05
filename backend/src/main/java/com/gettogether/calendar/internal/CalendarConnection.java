package com.gettogether.calendar.internal;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Generated;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "calendar_connections")
class CalendarConnection {

    @Id
    private Long userId;

    private String googleEmail;

    @JsonIgnore
    @Column(nullable = false, columnDefinition = "TEXT")
    private String accessToken;

    @JsonIgnore
    @Column(nullable = false, columnDefinition = "TEXT")
    private String refreshToken;

    @Column(nullable = false)
    private Instant expiresAt;

    @Column(nullable = false)
    private UUID generation;

    @Generated
    @Column(insertable = false, updatable = false)
    private Instant connectedAt;

    protected CalendarConnection() {
    }

    CalendarConnection(Long userId, String googleEmail, String accessToken, String refreshToken, Instant expiresAt) {
        this.userId = Objects.requireNonNull(userId);
        this.googleEmail = googleEmail;
        this.accessToken = Objects.requireNonNull(accessToken);
        this.refreshToken = Objects.requireNonNull(refreshToken);
        this.expiresAt = Objects.requireNonNull(expiresAt);
        this.generation = UUID.randomUUID();
    }

    Long getUserId() {
        return userId;
    }

    String getGoogleEmail() {
        return googleEmail;
    }

    String getAccessToken() {
        return accessToken;
    }

    String getRefreshToken() {
        return refreshToken;
    }

    Instant getExpiresAt() {
        return expiresAt;
    }

    Instant getConnectedAt() {
        return connectedAt;
    }

    UUID getGeneration() {
        return generation;
    }

    void refreshCredentials(String newAccessToken, String newRefreshToken, Instant newExpiresAt) {
        accessToken = newAccessToken;
        if (newRefreshToken != null) {
            refreshToken = newRefreshToken;
        }
        expiresAt = newExpiresAt;
    }

    boolean hasSameCredentials(CalendarConnection other) {
        return generation.equals(other.generation) && accessToken.equals(other.accessToken)
                && refreshToken.equals(other.refreshToken)
                && expiresAt.equals(other.expiresAt);
    }
}
