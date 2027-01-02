package com.gettogether.events.internal;

import com.gettogether.events.EventStatus;
import com.gettogether.shared.EventCategory;
import jakarta.persistence.Entity;
import jakarta.persistence.Column;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "events")
public class Event {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String title;

    private String description;

    @Enumerated(EnumType.STRING)
    private EventCategory category;

    private Instant startsAt;

    private Instant endsAt;

    private String city;

    private String locationName;

    private Double latitude;

    private Double longitude;

    private String imageUrl;

    private String ticketUrl;

    private Integer capacity;

    private Long organizerId;

    @Column(insertable = false, updatable = false)
    private int goingCount;

    private Instant createdAt;

    @Enumerated(EnumType.STRING)
    private EventStatus status = EventStatus.PENDING;

    /** Grows with every change that needs checking again. */
    private int revision;

    /** Why the event is in the admins' queue, or why it was rejected. */
    private String reviewReason;

    /** Set while the event waits for an admin. */
    private Instant flaggedAt;

    private Instant publishedAt;

    /** Once rejected, only an admin can publish the event again. */
    private boolean requiresAdmin;

    protected Event() {
    }

    Event(Long organizerId, CreateEventRequest request) {
        this.organizerId = organizerId;
        this.createdAt = Instant.now();
        apply(request);
    }

    /** Whether saving the request would change anything that is checked before publishing. Capacity is not. */
    boolean contentDiffersFrom(CreateEventRequest request) {
        return !Objects.equals(title, request.title())
                || !Objects.equals(description, request.description())
                || category != request.category()
                || !Objects.equals(startsAt, request.startsAt())
                || !Objects.equals(endsAt, request.endsAt())
                || !Objects.equals(city, request.city())
                || !Objects.equals(locationName, request.locationName())
                || !Objects.equals(latitude, request.latitude())
                || !Objects.equals(longitude, request.longitude())
                || !Objects.equals(ticketUrl, request.ticketUrl());
    }

    void update(CreateEventRequest request) {
        apply(request);
    }

    /**
     * Takes the event out of public view until it is checked again.
     *
     * @return false when only an admin can do that check, so the event went straight to their queue
     */
    boolean submit() {
        status = EventStatus.PENDING;
        revision++;
        reviewReason = null;
        flaggedAt = null;
        if (requiresAdmin) {
            flag("Changed after being rejected");
            return false;
        }
        return true;
    }

    boolean awaitsCheck(int checkedRevision) {
        return status == EventStatus.PENDING && flaggedAt == null && revision == checkedRevision;
    }

    boolean isQueued(int shownRevision) {
        return status == EventStatus.PENDING && flaggedAt != null && revision == shownRevision;
    }

    void flag(String reason) {
        reviewReason = reason;
        flaggedAt = Instant.now();
    }

    /** @return whether this is the first time the event becomes visible */
    boolean publish() {
        boolean first = publishedAt == null;
        status = EventStatus.PUBLISHED;
        reviewReason = null;
        flaggedAt = null;
        requiresAdmin = false;
        if (first) {
            publishedAt = Instant.now();
        }
        return first;
    }

    void reject(String reason) {
        status = EventStatus.REJECTED;
        reviewReason = reason;
        flaggedAt = null;
        requiresAdmin = true;
    }

    void changeImage(String imageUrl) {
        this.imageUrl = imageUrl;
    }

    private void apply(CreateEventRequest request) {
        this.title = request.title();
        this.description = request.description();
        this.category = request.category();
        this.startsAt = request.startsAt();
        this.endsAt = request.endsAt();
        this.city = request.city();
        this.locationName = request.locationName();
        this.latitude = request.latitude();
        this.longitude = request.longitude();
        this.capacity = request.capacity();
        this.ticketUrl = request.ticketUrl();
    }

    public Long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public EventCategory getCategory() {
        return category;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getEndsAt() {
        return endsAt;
    }

    public String getCity() {
        return city;
    }

    public String getLocationName() {
        return locationName;
    }

    public Double getLatitude() {
        return latitude;
    }

    public Double getLongitude() {
        return longitude;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public String getTicketUrl() {
        return ticketUrl;
    }

    public Integer getCapacity() {
        return capacity;
    }

    public Long getOrganizerId() {
        return organizerId;
    }

    public int getGoingCount() {
        return goingCount;
    }

    public EventStatus getStatus() {
        return status;
    }

    public int getRevision() {
        return revision;
    }

    public String getReviewReason() {
        return reviewReason;
    }

    /** The reason is only for the organizer once an admin decided; what the automatic check saw stays private. */
    public String getRejectionReason() {
        return status == EventStatus.REJECTED ? reviewReason : null;
    }

    public Instant getFlaggedAt() {
        return flaggedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}