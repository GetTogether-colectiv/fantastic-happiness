package com.gettogether.posts.internal;

import com.gettogether.shared.BadRequestException;
import com.gettogether.shared.ConflictException;
import com.gettogether.shared.ForbiddenException;
import com.gettogether.shared.NotFoundException;
import com.gettogether.shared.PhotoStorage;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Transactional
class PostPhotoService {

    private static final int MAX_PHOTOS_PER_POST = 3;
    private static final String NOT_POST_AUTHOR = "NOT_POST_AUTHOR";
    private static final String TOO_MANY_PHOTOS_MESSAGE = "A post can have at most " + MAX_PHOTOS_PER_POST + " photos";
    private static final String CONCURRENT_UPLOAD_MESSAGE = "Photos were added at the same time, please try again";

    private final PostRepository postRepository;
    private final PostPhotoRepository postPhotoRepository;
    private final PhotoStorage photoStorage;

    PostPhotoService(PostRepository postRepository, PostPhotoRepository postPhotoRepository,
            PhotoStorage photoStorage) {
        this.postRepository = postRepository;
        this.postPhotoRepository = postPhotoRepository;
        this.photoStorage = photoStorage;
    }

    /** Returns the URLs of all the post's photos, so the client can show the post without reloading it. */
    List<String> addPhotos(Long userId, Long postId, List<MultipartFile> files) {
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new NotFoundException("Post " + postId + " not found"));
        if (!post.getUserId().equals(userId)) {
            throw new ForbiddenException(NOT_POST_AUTHOR);
        }
        long existingCount = postPhotoRepository.countByPostId(postId);
        if (existingCount + files.size() > MAX_PHOTOS_PER_POST) {
            throw new BadRequestException(TOO_MANY_PHOTOS_MESSAGE);
        }
        // Validate every file before saving any, so one bad file does not leave the others half uploaded.
        files.forEach(photoStorage::validate);

        int position = (int) existingCount;
        for (MultipartFile file : files) {
            String fileName = photoStorage.store(file);
            try {
                postPhotoRepository.saveAndFlush(new PostPhoto(postId, fileName, position++));
            } catch (DataIntegrityViolationException exception) {
                // UNIQUE (post_id, position) stops two parallel uploads from going past the limit.
                throw new ConflictException(CONCURRENT_UPLOAD_MESSAGE);
            }
        }
        return findPhotoUrls(List.of(postId)).getOrDefault(postId, List.of());
    }

    @Transactional(readOnly = true)
    Map<Long, List<String>> findPhotoUrls(Collection<Long> postIds) {
        return postPhotoRepository.findByPostIdInOrderByPosition(postIds).stream()
                .collect(Collectors.groupingBy(PostPhoto::getPostId,
                        Collectors.mapping(photo -> photoStorage.urlOf(photo.getFileName()), Collectors.toList())));
    }
}
