package com.gettogether.calendar.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

interface CalendarConnectionRepository extends JpaRepository<CalendarConnection, Long> {

    @Query("select c.generation from CalendarConnection c where c.userId = :userId")
    Optional<UUID> findGeneration(long userId);
}
