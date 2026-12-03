package com.gettogether.notifications.internal;

import java.util.Map;

record LiveNotification(String type, Map<String, Object> payload) {

    static final String FRIEND_REQUEST_DECLINED = "FRIEND_REQUEST_DECLINED";
    static final String FRIEND_REQUEST_ACCEPTED = "FRIEND_REQUEST_ACCEPTED";
    static final String FRIEND_REQUEST_CANCELLED = "FRIEND_REQUEST_CANCELLED";
}
