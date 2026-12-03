package com.gettogether.social;

public record FriendRequestDeclined(Long requestId, Long requesterId, Long addresseeId) {
}
