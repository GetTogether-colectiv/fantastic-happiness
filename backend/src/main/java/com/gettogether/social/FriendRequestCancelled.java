package com.gettogether.social;

public record FriendRequestCancelled(Long requestId, Long requesterId, Long addresseeId) {
}
