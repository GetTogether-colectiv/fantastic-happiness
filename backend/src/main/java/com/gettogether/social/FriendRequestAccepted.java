package com.gettogether.social;

public record FriendRequestAccepted(Long requestId, Long requesterId, Long addresseeId) {
}
