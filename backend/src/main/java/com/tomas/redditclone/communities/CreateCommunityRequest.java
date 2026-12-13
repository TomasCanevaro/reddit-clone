package com.tomas.redditclone.communities;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateCommunityRequest(
        @NotBlank(message = "Name is required.")
        @Pattern(regexp = "[A-Za-z0-9_]{3,21}",
                message = "Name must be 3–21 letters, numbers, or underscores.")
        String name,
        @NotBlank(message = "Title is required.")
        @Size(max = 100, message = "Title must be at most 100 characters.")
        String title,
        @Size(max = 500, message = "Description must be at most 500 characters.")
        String description) {
}
