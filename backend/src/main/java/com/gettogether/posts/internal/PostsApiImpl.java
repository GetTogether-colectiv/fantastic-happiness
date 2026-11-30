package com.gettogether.posts.internal;

import com.gettogether.posts.PostsApi;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Set;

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
}
