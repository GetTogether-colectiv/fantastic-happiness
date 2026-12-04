package com.gettogether.calendar.internal;

import org.springframework.data.jpa.repository.JpaRepository;

interface CalendarConnectionRepository extends JpaRepository<CalendarConnection, Long> {
}
