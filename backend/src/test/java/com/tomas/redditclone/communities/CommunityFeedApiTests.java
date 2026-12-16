package com.tomas.redditclone.communities;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CommunityFeedApiTests {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbcTemplate;

    private long creatorId;
    private long communityId;
    private String communityName;

    @BeforeEach
    void createIsolatedCommunity() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        creatorId = jdbcTemplate.queryForObject(
                "INSERT INTO users (username, password_hash) VALUES (?, ?) RETURNING id",
                Long.class, "User_" + suffix, "test-only-hash-placeholder");
        communityName = "feed_" + suffix;
        communityId = createCommunity(communityName);
    }

    @Test
    void existingEmptyCommunityHasPublicEmptyFeed() throws Exception {
        mockMvc.perform(get("/api/communities/{name}/posts", communityName))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void nonexistentCommunityReturns404RatherThanEmptyFeed() throws Exception {
        mockMvc.perform(get("/api/communities/{name}/posts", "missing_" + communityName.substring(5)))
                .andExpect(status().isNotFound())
                .andExpect(content().string(""));
    }

    @Test
    void onlyReturnsSelectedCommunityPostsNewestFirstWithIdTieBreaker() throws Exception {
        var older = OffsetDateTime.parse("2026-01-01T10:00:00Z");
        var newer = older.plusDays(1);
        insertPost("Oldest", communityId, older);
        insertPost("Middle", communityId, newer);
        Long latestId = insertPost("Latest tie", communityId, newer);
        long otherCommunity = createCommunity("other_" + communityName.substring(5));
        insertPost("Other community", otherCommunity, newer.plusDays(1));
        insertPost("Unassigned legacy post", null, newer.plusDays(2));

        mockMvc.perform(get("/api/communities/{name}/posts", communityName))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].id").value(latestId))
                .andExpect(jsonPath("$[0].title").value("Latest tie"))
                .andExpect(jsonPath("$[1].title").value("Middle"))
                .andExpect(jsonPath("$[2].title").value("Oldest"))
                .andExpect(jsonPath("$[0].community.id").value(communityId))
                .andExpect(jsonPath("$[0].community.name").value(communityName))
                .andExpect(jsonPath("$[0].author.id").value(creatorId))
                .andExpect(jsonPath("$[0].author.passwordHash").doesNotExist());
    }

    @Test
    void capsCommunityFeedAt50NewestPosts() throws Exception {
        var timestamp = OffsetDateTime.parse("2026-01-01T10:00:00Z");
        for (int index = 0; index < 51; index++) insertPost("Post " + index, communityId, timestamp.plusMinutes(index));
        mockMvc.perform(get("/api/communities/{name}/posts", communityName))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(50))
                .andExpect(jsonPath("$[0].title").value("Post 50"))
                .andExpect(jsonPath("$[49].title").value("Post 1"));
    }

    @Test
    void communityFeedLookupIsCaseInsensitive() throws Exception {
        insertPost("Found by uppercase name", communityId, OffsetDateTime.now());
        mockMvc.perform(get("/api/communities/{name}/posts", communityName.toUpperCase(Locale.ROOT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Found by uppercase name"));
    }

    private long createCommunity(String name) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO communities (name, title, created_by) VALUES (?, ?, ?) RETURNING id",
                Long.class, name, "Test community", creatorId);
    }

    private Long insertPost(String title, Long community, OffsetDateTime createdAt) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO posts (title, author_id, community_id, created_at) VALUES (?, ?, ?, ?) RETURNING id",
                Long.class, title, creatorId, community, createdAt);
    }
}
