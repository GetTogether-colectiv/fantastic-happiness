package com.gettogether.calendar.internal;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.gettogether.TestcontainersConfiguration;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class CalendarConnectionRepositoryTests {

    private static final long USER_ID = 1L;
    private static final String GOOGLE_EMAIL = "calendar@example.test";
    private static final String ACCESS_TOKEN = "dummy-access-token";
    private static final String REFRESH_TOKEN = "dummy-refresh-token";
    private static final Instant EXPIRES_AT = Instant.parse("2030-01-01T10:00:00Z");

    @Autowired
    private CalendarConnectionRepository repository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void persistsConnectionAndReadsDatabaseGeneratedTimestamp() {
        CalendarConnection saved = repository.saveAndFlush(connection());
        assertThat(saved.getConnectedAt()).isNotNull();
        entityManager.clear();

        CalendarConnection stored = repository.findById(USER_ID).orElseThrow();
        assertThat(stored.getUserId()).isEqualTo(USER_ID);
        assertThat(stored.getGoogleEmail()).isEqualTo(GOOGLE_EMAIL);
        assertThat(stored.getAccessToken()).isEqualTo(ACCESS_TOKEN);
        assertThat(stored.getRefreshToken()).isEqualTo(REFRESH_TOKEN);
        assertThat(stored.getExpiresAt()).isEqualTo(EXPIRES_AT);
        assertThat(stored.getConnectedAt()).isEqualTo(saved.getConnectedAt());
    }

    @Test
    void savesAReplacementForTheSameUserWithoutDuplicatingTheRow() {
        Instant connectedAt = repository.saveAndFlush(connection()).getConnectedAt();
        entityManager.clear();

        Instant newExpiry = EXPIRES_AT.plusSeconds(3600);
        repository.saveAndFlush(new CalendarConnection(
                USER_ID, null, "dummy-new-access", "dummy-new-refresh", newExpiry));
        entityManager.clear();

        assertThat(repository.findAll()).singleElement().satisfies(stored -> {
            assertThat(stored.getUserId()).isEqualTo(USER_ID);
            assertThat(stored.getGoogleEmail()).isNull();
            assertThat(stored.getAccessToken()).isEqualTo("dummy-new-access");
            assertThat(stored.getRefreshToken()).isEqualTo("dummy-new-refresh");
            assertThat(stored.getExpiresAt()).isEqualTo(newExpiry);
            assertThat(stored.getConnectedAt()).isEqualTo(connectedAt);
        });
    }

    @Test
    void omitsTokensFromJsonAndStringOutput() {
        CalendarConnection connection = connection();
        JsonMapper mapper = JsonMapper.builder()
                .addMixIn(CalendarConnection.class, FieldVisibility.class)
                .build();

        assertThat(mapper.writeValueAsString(connection))
                .contains(GOOGLE_EMAIL)
                .doesNotContain("accessToken", "refreshToken", ACCESS_TOKEN, REFRESH_TOKEN);
        assertThat(connection.toString()).doesNotContain(ACCESS_TOKEN, REFRESH_TOKEN);
    }

    private CalendarConnection connection() {
        return new CalendarConnection(USER_ID, GOOGLE_EMAIL, ACCESS_TOKEN, REFRESH_TOKEN, EXPIRES_AT);
    }

    @JsonAutoDetect(fieldVisibility = JsonAutoDetect.Visibility.ANY)
    private interface FieldVisibility {
    }
}
