package com.gettogether.notifications.internal;

import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
@EnableScheduling
class RatingReminderJob {

    static final String SCHEDULER = "notificationScheduler";

    private final NotificationService notificationService;

    RatingReminderJob(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    // Its own scheduler, so a slow run cannot hold up the chat scheduler (the only other TaskScheduler in the app).
    @Bean(SCHEDULER)
    static ThreadPoolTaskScheduler notificationScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setThreadNamePrefix("notifications-");
        return scheduler;
    }

    @Scheduled(cron = "0 0 * * * *", scheduler = SCHEDULER)
    void sendRatingReminders() {
        notificationService.createRatingReminders(Instant.now());
    }
}
