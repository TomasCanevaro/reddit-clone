package com.tomas.redditclone.communities;

public class CommunityNameTakenException extends RuntimeException {

    public CommunityNameTakenException() {
        super("That community name is already taken.");
    }
}
