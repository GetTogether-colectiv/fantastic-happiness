package com.gettogether.social.internal;

import com.gettogether.events.EventSummary;
import com.gettogether.users.UserSummary;

import java.util.List;

record FriendsEvent(EventSummary event, List<UserSummary> friends) {
}