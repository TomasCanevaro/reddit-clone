package com.tomas.redditclone.posts;

import com.tomas.redditclone.users.AccountPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/posts")
public class PostController {

    private final PostRepository postRepository;
    private final PostCreationService postCreationService;

    public PostController(PostRepository postRepository, PostCreationService postCreationService) {
        this.postRepository = postRepository;
        this.postCreationService = postCreationService;
    }

    @GetMapping
    public List<Post> listPosts() {
        return postRepository.findLatest();
    }

    @GetMapping("/{id}")
    public ResponseEntity<Post> getPost(@PathVariable("id") long id) {
        return ResponseEntity.of(postRepository.findById(id));
    }

    @PostMapping(consumes = "application/json")
    public ResponseEntity<Post> createPost(@Valid @RequestBody CreatePostRequest request,
                                          @AuthenticationPrincipal AccountPrincipal account) {
        Post post = postCreationService.create(request, account.profile().id());
        return ResponseEntity.created(URI.create("/api/posts/" + post.id())).body(post);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail invalidPost(MethodArgumentNotValidException exception) {
        Map<String, String> errors = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors().forEach(error ->
                errors.putIfAbsent(error.getField(), error.getDefaultMessage()));
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Check the post fields.");
        problem.setProperty("errors", errors);
        return problem;
    }

    @ExceptionHandler(InvalidCommunityException.class)
    ProblemDetail invalidCommunity(InvalidCommunityException exception) {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Check the post fields.");
        problem.setProperty("errors", Map.of("communityId", exception.getMessage()));
        return problem;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail invalidJson() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Provide a valid post JSON object.");
    }
}
