package com.gettogether.recap.internal;

import com.gettogether.events.EventSummary;
import com.gettogether.events.EventsApi;
import com.gettogether.shared.BadRequestException;
import com.gettogether.shared.ServiceUnavailableException;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Month;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Writing a wrapped can take minutes with a local model, so it runs as a background job per user. Asking again while
 * it runs joins the same job, and the finished result is kept, so leaving the page never starts the work twice.
 */
@Service
class WrappedService {

    private static final String DISABLED_MESSAGE = "AI Wrapped is not enabled on this server";
    private static final String FAILED_MESSAGE = "AI Wrapped could not be generated right now, try again later";
    private static final String NOT_ENOUGH_EVENTS_MESSAGE =
            "Attend at least " + StatsService.MIN_EVENTS_TO_UNLOCK + " events in %d to get your AI Wrapped";

    private final RecapDataLoader dataLoader;
    private final EventsApi eventsApi;
    private final ObjectProvider<WrappedStoryGenerator> generator;
    private final WrappedProperties properties;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final Map<Long, Job> jobs = new ConcurrentHashMap<>();

    WrappedService(RecapDataLoader dataLoader, EventsApi eventsApi, ObjectProvider<WrappedStoryGenerator> generator,
            WrappedProperties properties) {
        this.dataLoader = dataLoader;
        this.eventsApi = eventsApi;
        this.generator = generator;
        this.properties = properties;
    }

    private static final class Job {
        private final CompletableFuture<WrappedResponse> result;
        private volatile Instant finishedAt;

        Job(CompletableFuture<WrappedResponse> result) {
            this.result = result;
            result.whenComplete((response, failure) -> finishedAt = Instant.now());
        }

        boolean isRunning() {
            return !result.isDone();
        }

        boolean succeeded() {
            return result.isDone() && !result.isCompletedExceptionally();
        }
    }

    private record Prepared(int year, RecapStats stats, List<EventSummary> picked, WrappedPrompt prompt) {
    }

    /** The current year, except in January, when the year that just ended is the one worth looking back on. */
    static int wrappedYear(LocalDate today) {
        return today.getMonth() == Month.JANUARY ? today.getYear() - 1 : today.getYear();
    }

    /** Starts writing the user's wrapped, or joins the job already running or finished and still fresh. */
    WrappedStatus startFor(Long userId, boolean fresh) {
        WrappedStoryGenerator storyGenerator = requireGenerator();
        Job job = jobs.compute(userId, (id, existing) -> reusable(existing, fresh) ? existing : begin(userId, storyGenerator));
        return statusOf(job);
    }

    WrappedStatus statusFor(Long userId) {
        requireGenerator();
        Job job = jobs.get(userId);
        return job == null ? WrappedStatus.none() : statusOf(job);
    }

    @PreDestroy
    void stop() {
        executor.shutdownNow();
    }

    private boolean reusable(Job existing, boolean fresh) {
        if (existing == null) {
            return false;
        }
        if (existing.isRunning()) {
            return true;
        }
        Duration maxAge = fresh ? properties.refreshCooldown() : properties.cacheTtl();
        return existing.succeeded() && existing.finishedAt.plus(maxAge).isAfter(Instant.now());
    }

    private Job begin(Long userId, WrappedStoryGenerator storyGenerator) {
        Prepared prepared = prepare(userId);
        return new Job(CompletableFuture.supplyAsync(() -> write(prepared, storyGenerator), executor));
    }

    private WrappedStoryGenerator requireGenerator() {
        WrappedStoryGenerator storyGenerator = generator.getIfAvailable();
        if (storyGenerator == null) {
            throw new ServiceUnavailableException(DISABLED_MESSAGE);
        }
        return storyGenerator;
    }

    private WrappedStatus statusOf(Job job) {
        if (job.isRunning()) {
            return WrappedStatus.generating();
        }
        try {
            return WrappedStatus.ready(job.result.join());
        } catch (CompletionException failure) {
            String message = failure.getCause() instanceof ServiceUnavailableException unavailable
                    ? unavailable.getMessage() : FAILED_MESSAGE;
            return WrappedStatus.failed(message);
        }
    }

    private Prepared prepare(Long userId) {
        int year = wrappedYear(LocalDate.now(StatsCalculator.EVENTS_TIME_ZONE));
        RecapData data = dataLoader.load(userId, Instant.now());
        List<EventSummary> events = data.attendedEvents().stream()
                .filter(event -> event.startsAt().atZone(StatsCalculator.EVENTS_TIME_ZONE).getYear() == year)
                .toList();
        if (events.size() < StatsService.MIN_EVENTS_TO_UNLOCK) {
            throw new BadRequestException(NOT_ENOUGH_EVENTS_MESSAGE.formatted(year));
        }
        Map<Long, Integer> ratings = data.ratings().entrySet().stream()
                .filter(entry -> events.stream().anyMatch(event -> event.id().equals(entry.getKey())))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        RecapStats stats = StatsCalculator.calculate(events, ratings, Map.of(), FriendsAtEvents.NONE);
        List<EventSummary> picked = WrappedEventPicker.pick(events, ratings, stats.favoriteCategory().category());
        Map<Long, String> descriptions = eventsApi.findDescriptions(picked.stream().map(EventSummary::id).toList());
        return new Prepared(year, stats, picked, WrappedPrompt.of(year, stats, picked, descriptions, ratings));
    }

    private static WrappedResponse write(Prepared prepared, WrappedStoryGenerator storyGenerator) {
        WrappedPrompt prompt = prepared.prompt();
        WrappedStoryGenerator.GeneratedStory generated = storyGenerator.generate(prompt,
                new WrappedValidator(prompt.allowedEventIds(), prompt.marker()));
        return toResponse(prepared, generated);
    }

    private static WrappedResponse toResponse(Prepared prepared, WrappedStoryGenerator.GeneratedStory generated) {
        Map<Long, EventSummary> byId = prepared.picked().stream()
                .collect(Collectors.toMap(EventSummary::id, Function.identity()));
        WrappedStory story = generated.story();
        List<WrappedResponse.Page> pages = story.pages().stream()
                .map(page -> new WrappedResponse.Page(page.kind(), page.title(), page.body(),
                        Objects.requireNonNullElse(page.eventIds(), List.<Long>of()).stream()
                                .map(byId::get)
                                .map(event -> new WrappedResponse.EventRef(event.id(), event.title(), event.imageUrl()))
                                .toList()))
                .toList();
        RecapStats stats = prepared.stats();
        return new WrappedResponse(prepared.year(), stats.eventsAttended(), stats.hoursSpent(),
                stats.favoriteCategory().category(), generated.provider(), story.headline(), story.personality(), pages);
    }
}
