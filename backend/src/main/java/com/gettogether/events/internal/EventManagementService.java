package com.gettogether.events.internal;

import com.gettogether.events.EventDetails;
import com.gettogether.events.EventSubmitted;
import com.gettogether.shared.ForbiddenException;
import com.gettogether.shared.NotFoundException;
import com.gettogether.shared.PhotoStorage;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Service
@Transactional
class EventManagementService {

    private static final String NOT_ORGANIZER_MESSAGE = "Only the organizer can edit this event";

    private final EventRepository eventRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final PhotoStorage photoStorage;

    EventManagementService(EventRepository eventRepository, ApplicationEventPublisher eventPublisher,
            PhotoStorage photoStorage) {
        this.eventRepository = eventRepository;
        this.eventPublisher = eventPublisher;
        this.photoStorage = photoStorage;
    }

    EventDetails create(Long organizerId, CreateEventRequest request) {
        Event event = eventRepository.save(new Event(organizerId, request));
        submit(event);
        return EventMapper.toDetails(event);
    }

    EventDetails update(Long eventId, Long currentUserId, CreateEventRequest request) {
        Event event = findOrganizedBy(currentUserId, eventId);
        boolean needsCheck = event.contentDiffersFrom(request);
        event.update(request);
        if (needsCheck) {
            submit(event);
        }
        return EventMapper.toDetails(event);
    }

    EventDetails uploadCover(Long eventId, Long currentUserId, MultipartFile file) {
        Event event = findOrganizedBy(currentUserId, eventId);
        changeCover(event, photoStorage.urlOf(photoStorage.store(file)));
        return EventMapper.toDetails(event);
    }

    EventDetails removeCover(Long eventId, Long currentUserId) {
        Event event = findOrganizedBy(currentUserId, eventId);
        changeCover(event, null);
        return EventMapper.toDetails(event);
    }

    private void changeCover(Event event, String newUrl) {
        String oldUrl = event.getImageUrl();
        // Files don't roll back with the transaction, so only the cover that ends up unused is deleted, at the end.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                photoStorage.deleteByUrl(status == STATUS_COMMITTED ? oldUrl : newUrl);
            }
        });
        event.changeImage(newUrl);
        submit(event);
    }

    private void submit(Event event) {
        if (event.submit()) {
            eventPublisher.publishEvent(new EventSubmitted(event.getId(), event.getRevision()));
        }
    }

    @Transactional(readOnly = true)
    List<OrganizedEvent> findOrganized(Long organizerId) {
        return eventRepository.findByOrganizerIdOrderByCreatedAtDesc(organizerId).stream()
                .map(OrganizedEvent::from)
                .toList();
    }

    /** Locks the event, so saving the form and changing the cover at the same time can't undo each other. */
    private Event findOrganizedBy(Long userId, Long eventId) {
        Event event = eventRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> new NotFoundException("Event " + eventId + " not found"));
        if (!event.getOrganizerId().equals(userId)) {
            throw new ForbiddenException(NOT_ORGANIZER_MESSAGE);
        }
        return event;
    }
}