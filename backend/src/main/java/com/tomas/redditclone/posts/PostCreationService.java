package com.tomas.redditclone.posts;

import org.springframework.stereotype.Service;

@Service
public class PostCreationService {

    private final PostRepository postRepository;

    public PostCreationService(PostRepository postRepository) {
        this.postRepository = postRepository;
    }

    public Post create(CreatePostRequest request, long authorId) {
        return postRepository.create(request.title().strip(),
                request.body() == null ? "" : request.body(), authorId);
    }
}
