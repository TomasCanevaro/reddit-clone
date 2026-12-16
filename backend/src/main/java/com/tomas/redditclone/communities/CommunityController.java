package com.tomas.redditclone.communities;

import com.tomas.redditclone.users.AccountPrincipal;
import com.tomas.redditclone.posts.Post;
import com.tomas.redditclone.posts.PostRepository;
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
@RequestMapping("/api/communities")
public class CommunityController {

    private final CommunityRepository communityRepository;
    private final CommunityCreationService communityCreationService;
    private final PostRepository postRepository;

    public CommunityController(CommunityRepository communityRepository,
                               CommunityCreationService communityCreationService,
                               PostRepository postRepository) {
        this.communityRepository = communityRepository;
        this.communityCreationService = communityCreationService;
        this.postRepository = postRepository;
    }

    @GetMapping
    public List<Community> listCommunities() {
        return communityRepository.findAll();
    }

    @GetMapping("/{name}")
    public ResponseEntity<Community> getCommunity(@PathVariable("name") String name) {
        return ResponseEntity.of(communityRepository.findByName(name));
    }

    @GetMapping("/{name}/posts")
    public ResponseEntity<List<Post>> getCommunityPosts(@PathVariable("name") String name) {
        return ResponseEntity.of(communityRepository.findByName(name)
                .map(community -> postRepository.findLatestInCommunity(community.id())));
    }

    @PostMapping(consumes = "application/json")
    public ResponseEntity<Community> createCommunity(@Valid @RequestBody CreateCommunityRequest request,
                                                    @AuthenticationPrincipal AccountPrincipal account) {
        Community community = communityCreationService.create(request, account.profile().id());
        return ResponseEntity.created(URI.create("/api/communities/" + community.name())).body(community);
    }

    @ExceptionHandler(CommunityNameTakenException.class)
    ProblemDetail nameTaken(CommunityNameTakenException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail invalidCommunity(MethodArgumentNotValidException exception) {
        Map<String, String> errors = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors().forEach(error ->
                errors.putIfAbsent(error.getField(), error.getDefaultMessage()));
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Check the community fields.");
        problem.setProperty("errors", errors);
        return problem;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail invalidJson() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Provide a valid community JSON object.");
    }
}
