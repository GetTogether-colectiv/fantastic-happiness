package com.gettogether.posts;

import java.util.Set;

public interface PostsApi {

    /**
     * IDs of the users who already wrote a post about the given event.
     */
    Set<Long> userIdsWhoPosted(Long eventId);
}
