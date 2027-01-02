package com.gettogether.events.internal;

import com.gettogether.events.EventPublished;
import com.gettogether.events.EventReviewApi;
import com.gettogether.events.EventStatus;
import com.gettogether.events.EventSubmitted;
import com.gettogether.events.SubmittedEvent;
import com.gettogether.shared.ConflictException;
import com.gettogether.shared.NotFoundException;
import com.gettogether.users.UserSummary;
import com.gettogether.users.UsersApi;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Collectors;

@Service
@Transactional
class EventReviewService implements EventReviewApi {

    private static final int MAX_REASON_LENGTH = 500;
    private static final String NOT_IN_QUEUE = "This event changed or was already reviewed. Reload the list";

    private final EventRepository eventRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final UsersApi usersApi;

    EventReviewService(EventRepository eventRepository, ApplicationEventPublisher eventPublisher, UsersApi usersApi) {
        this.eventRepository = eventRepository;
        this.eventPublisher = eventPublisher;
        this.usersApi = usersApi;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<SubmittedEvent> findAwaitingCheck(Long eventId, int revision) {
        return eventRepository.findById(eventId)
                .filter(event -> event.awaitsCheck(revision))
                .map(event -> new SubmittedEvent(event.getId(), event.getRevision(), event.getTitle(),
                        event.getDescription(), event.getCategory(), event.getStartsAt(), event.getEndsAt(),
                        event.getCity(), event.getLocationName(), event.getImageUrl(),
                        event.getTicketUrl()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<EventSubmitted> findAllAwaitingCheck() {
        return eventRepository.findByStatusAndFlaggedAtIsNull(EventStatus.PENDING).stream()
                .map(event -> new EventSubmitted(event.getId(), event.getRevision()))
                .toList();
    }

    @Override
    public void approve(Long eventId, int revision) {
        ifAwaitingCheck(eventId, revision, this::publish);
    }

    @Override
    public void flag(Long eventId, int revision, String reason) {
        ifAwaitingCheck(eventId, revision, event -> event.flag(shortened(reason)));
    }

    @Transactional(readOnly = true)
    List<ReviewItem> queue() {
        List<Event> events = eventRepository.findByStatusAndFlaggedAtIsNotNullOrderByFlaggedAt(EventStatus.PENDING);
        Map<Long, String> organizerNames = usersApi.findByIds(
                        events.stream().map(Event::getOrganizerId).distinct().toList()).stream()
                .collect(Collectors.toMap(UserSummary::id, UserSummary::displayName));
        return events.stream()
                .map(event -> ReviewItem.from(event, organizerNames.get(event.getOrganizerId())))
                .toList();
    }

    void approveByAdmin(Long eventId, int revision) {
        publish(queued(eventId, revision));
    }

    void rejectByAdmin(Long eventId, int revision, String reason) {
        queued(eventId, revision).reject(shortened(reason));
    }

    private void ifAwaitingCheck(Long eventId, int revision, Consumer<Event> verdict) {
        eventRepository.findByIdForUpdate(eventId)
                .filter(event -> event.awaitsCheck(revision))
                .ifPresent(verdict);
    }

    /** The revision makes sure the admin decides on what they were shown, not on a newer edit. */
    private Event queued(Long eventId, int revision) {
        Event event = eventRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> new NotFoundException("Event " + eventId + " not found"));
        if (!event.isQueued(revision)) {
            throw new ConflictException(NOT_IN_QUEUE);
        }
        return event;
    }

    private void publish(Event event) {
        if (event.publish()) {
            eventPublisher.publishEvent(
                    new EventPublished(event.getId(), event.getCategory().name(), event.getOrganizerId()));
        }
    }

    private static String shortened(String reason) {
        if (reason == null || reason.isBlank()) {
            return null;
        }
        String text = reason.strip();
        return text.length() <= MAX_REASON_LENGTH ? text : text.substring(0, MAX_REASON_LENGTH);
    }
}
