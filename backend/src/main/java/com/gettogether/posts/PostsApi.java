package com.gettogether.posts;

import java.util.Map;
import java.util.Set;

public interface PostsApi {


    Set<Long> userIdsWhoPosted(Long eventId);

    Map<Long, Integer> ratingsBy(Long userId);
}
