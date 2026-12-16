package com.tomas.redditclone.posts;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreatePostRequest(
        @NotBlank(message = "Title is required.")
        @Size(max = 300, message = "Title must be at most 300 characters.")
        String title,
        @Size(max = 40_000, message = "Body must be at most 40,000 characters.")
        String body,
        @NotNull(message = "Choose a community.")
        @Positive(message = "Choose a valid community.")
        Long communityId) {
}
