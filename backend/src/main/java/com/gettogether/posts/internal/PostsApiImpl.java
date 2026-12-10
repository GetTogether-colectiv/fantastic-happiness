package com.gettogether.posts.internal;

import com.gettogether.posts.PostsApi;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
class PostsApiImpl implements PostsApi {

    private final PostRepository postRepository;

    PostsApiImpl(PostRepository postRepository) {
        this.postRepository = postRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Set<Long> userIdsWhoPosted(Long eventId) {
        return new HashSet<>(postRepository.findUserIdsByEventId(eventId));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, Integer> ratingsBy(Long userId) {
        // A user writes at most one post per event (UNIQUE (user_id, event_id)), so event IDs never repeat.
        return postRepository.findRatingsByUserId(userId).stream()
                .collect(Collectors.toMap(EventRating::getEventId, rating -> rating.getRating().intValue()));
    }
}
