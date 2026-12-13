package com.tomas.redditclone.communities;

import org.springframework.stereotype.Service;

import java.util.Locale;

@Service
public class CommunityCreationService {

    private final CommunityRepository communityRepository;

    public CommunityCreationService(CommunityRepository communityRepository) {
        this.communityRepository = communityRepository;
    }

    public Community create(CreateCommunityRequest request, long creatorId) {
        return communityRepository.create(request.name().toLowerCase(Locale.ROOT), request.title().strip(),
                        request.description() == null ? "" : request.description(), creatorId)
                .orElseThrow(CommunityNameTakenException::new);
    }
}
