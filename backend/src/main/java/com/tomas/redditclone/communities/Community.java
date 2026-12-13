package com.tomas.redditclone.communities;

import java.time.OffsetDateTime;

public record Community(long id, String name, String title, String description, OffsetDateTime createdAt) {
}
