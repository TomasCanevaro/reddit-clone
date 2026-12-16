package com.tomas.redditclone.posts;

public class InvalidCommunityException extends RuntimeException {
    public InvalidCommunityException() {
        super("Choose an existing community.");
    }
}
