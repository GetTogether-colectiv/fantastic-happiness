package com.gettogether.participation.internal;

import com.gettogether.participation.ParticipationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

interface ParticipationRepository extends JpaRepository<Participation, Long> {

    Optional<Participation> findByUserIdAndEventId(Long userId, Long eventId);

    boolean existsByUserIdAndEventIdAndStatus(Long userId, Long eventId, ParticipationStatus status);

    @Query("select p.userId from Participation p where p.eventId = :eventId and p.status = :status")
    List<Long> findUserIdsByEventIdAndStatus(Long eventId, ParticipationStatus status);

    @Query("select p.eventId from Participation p where p.userId = :userId and p.status = :status")
    List<Long> findEventIdsByUserIdAndStatus(Long userId, ParticipationStatus status);

    @Query("select p.eventId as eventId, count(p) as total from Participation p "
            + "where p.eventId in :eventIds and p.status = :status group by p.eventId")
    List<ParticipationCount> countByEventIds(Collection<Long> eventIds, ParticipationStatus status);

    @Query("select p.status as status, count(p) as total from Participation p "
            + "where p.userId = :userId group by p.status")
    List<StatusCount> countByUserIdGroupedByStatus(Long userId);

    @Query(value = """
            select e.category as category, p.status as status, count(*) as total
            from participations p
            join events e on e.id = p.event_id
            where p.user_id = :userId and p.created_at >= :since and e.status = 'PUBLISHED'
            group by e.category, p.status
            """, nativeQuery = true)
    List<CategoryStatusCount> countByUserIdAndCategorySince(Long userId, Instant since);

    @Query(value = """
            select other.user_id
            from participations mine
            join participations other on other.event_id = mine.event_id
            where mine.user_id = :userId
              and mine.status = 'GOING'
              and other.status = 'GOING'
              and other.user_id <> mine.user_id
            group by other.user_id
            having count(*) >= 2
            order by count(*) desc, other.user_id
            limit 20
            """, nativeQuery = true)
    List<Long> findSimilarUserIds(Long userId);

    @Query("select p.eventId as eventId, p.userId as userId from Participation p "
            + "where p.userId in :userIds and p.status = :status")
    List<EventUserIds> findEventUserIdsByUserIdsAndStatus(Collection<Long> userIds, ParticipationStatus status);
}
