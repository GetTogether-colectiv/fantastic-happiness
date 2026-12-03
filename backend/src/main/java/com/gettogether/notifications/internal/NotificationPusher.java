package com.gettogether.notifications.internal;

import com.gettogether.shared.UserQueues;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
class NotificationPusher {

    private final SimpMessagingTemplate messagingTemplate;

    NotificationPusher(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    void pushAfterCommit(Long userId, LiveNotification notification) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            push(userId, notification);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                push(userId, notification);
            }
        });
    }

    private void push(Long userId, LiveNotification notification) {
        messagingTemplate.convertAndSendToUser(userId.toString(), UserQueues.NOTIFICATIONS, notification);
    }
}
