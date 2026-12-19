package com.gettogether.events.internal;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface EventRepository extends JpaRepository<Event, Long>, JpaSpecificationExecutor<Event> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Event e where e.id = :id")
    Optional<Event> findByIdForUpdate(Long id);

    List<Event> findByEndsAtBetween(Instant from, Instant to);

    @Query("select distinct e.city from Event e where e.city is not null order by e.city")
    List<String> findCities();

    @Query("select distinct e.city from Event e where e.city is not null and e.startsAt > :now order by e.city")
    List<String> findCitiesWithEventsStartingAfter(Instant now);

    @Modifying(flushAutomatically = true)
    @Query(value = "UPDATE events SET going_count = :goingCount WHERE id = :id", nativeQuery = true)
    void updateGoingCount(Long id, int goingCount);
}
