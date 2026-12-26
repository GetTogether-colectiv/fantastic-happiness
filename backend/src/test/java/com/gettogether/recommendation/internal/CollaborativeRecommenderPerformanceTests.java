package com.gettogether.recommendation.internal;

import com.gettogether.TestcontainersConfiguration;
import com.gettogether.events.EventRanker;
import com.gettogether.events.EventSummary;
import com.gettogether.shared.EventCategory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class CollaborativeRecommenderPerformanceTests {

    private static final long SEEDED_USER_ID = 1L;
    private static final Duration RANKING_BUDGET = Duration.ofMillis(300);

    @Autowired
    private EventRanker eventRanker;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void collaborativeRankerIsPrimaryAndRanksTheSeedDataWithinTheBudget() {
        List<EventSummary> candidates = seedEvents();
        assertThat(eventRanker).isInstanceOf(CollaborativeRecommender.class);
        assertThat(candidates).hasSizeGreaterThanOrEqualTo(200);
        eventRanker.rank(SEEDED_USER_ID, candidates); // Warm database and runtime caches before measuring.
        List<Duration> timings = new ArrayList<>();
        List<?> ranked = List.of();
        for (int run = 0; run < 5; run++) {
            long started = System.nanoTime();
            ranked = eventRanker.rank(SEEDED_USER_ID, candidates);
            timings.add(Duration.ofNanos(System.nanoTime() - started));
        }
        timings.sort(Comparator.naturalOrder());
        Duration median = timings.get(timings.size() / 2);

        assertThat(ranked).hasSameSizeAs(candidates);
        assertThat(median).isLessThan(RANKING_BUDGET);
    }

    private List<EventSummary> seedEvents() {
        return jdbc.query("select id, category, starts_at, ends_at from events order by id", (result, row) ->
                new EventSummary(
                        result.getLong("id"),
                        "Seed event " + row,
                        EventCategory.valueOf(result.getString("category")),
                        result.getTimestamp("starts_at").toInstant(),
                        result.getTimestamp("ends_at").toInstant(),
                        "",
                        "",
                        null,
                        null,
                        null,
                        null,
                        0,
                        null));
    }
}
