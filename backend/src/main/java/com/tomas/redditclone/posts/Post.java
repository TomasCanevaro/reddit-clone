package com.tomas.redditclone.posts;

import java.time.OffsetDateTime;

public record Post(long id, String title, String body, OffsetDateTime createdAt, Author author, Community community) {

    public record Author(long id, String username) {
    }

    public record Community(long id, String name) {
    }
}
