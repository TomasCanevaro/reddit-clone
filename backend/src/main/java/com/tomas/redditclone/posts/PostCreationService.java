package com.tomas.redditclone.posts;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PostCreationService {

    private final PostRepository postRepository;

    public PostCreationService(PostRepository postRepository) {
        this.postRepository = postRepository;
    }

    @Transactional
    public Post create(CreatePostRequest request, long authorId) {
        long id = postRepository.create(request.title().strip(),
                request.body() == null ? "" : request.body(), authorId, request.communityId())
                .orElseThrow(InvalidCommunityException::new);
        return postRepository.findById(id)
                .orElseThrow(() -> new IllegalStateException("Created post could not be read back."));
    }
}
