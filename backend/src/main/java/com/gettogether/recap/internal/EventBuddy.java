package com.gettogether.recap.internal;

/** The friend who went to the most of the user's attended events. */
record EventBuddy(Long userId, String name, String avatarUrl, int sharedEvents) {
}
