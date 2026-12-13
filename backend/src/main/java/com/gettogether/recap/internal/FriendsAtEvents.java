package com.gettogether.recap.internal;

record FriendsAtEvents(EventBuddy buddy, int eventsWithFriends) {

    static final FriendsAtEvents NONE = new FriendsAtEvents(null, 0);
}
