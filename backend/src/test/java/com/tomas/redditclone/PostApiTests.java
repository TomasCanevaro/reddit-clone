package com.tomas.redditclone;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PostApiTests {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @BeforeEach
    void isolatePostsWithinRolledBackTransaction() {
        jdbcTemplate.update("DELETE FROM posts");
    }

    @Test
    void returnsEmptyArrayWhenThereAreNoPosts() throws Exception {
        mockMvc.perform(get("/api/posts"))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void returnsPostsNewestFirstAndUsesIdToBreakTimestampTies() throws Exception {
        var older = OffsetDateTime.parse("2026-01-01T10:00:00Z");
        var newer = older.plusDays(1);
        insertPost("Older", "First body", older);
        insertPost("Newer", "Second body", newer);
        Long latestId = insertPost("Newest tie", "Third body", newer);

        mockMvc.perform(get("/api/posts"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].id").value(latestId))
                .andExpect(jsonPath("$[0].title").value("Newest tie"))
                .andExpect(jsonPath("$[0].body").value("Third body"))
                .andExpect(jsonPath("$[0].createdAt").isString())
                .andExpect(jsonPath("$[1].title").value("Newer"))
                .andExpect(jsonPath("$[2].title").value("Older"));
    }

    @Test
    void returnsOnlyThe50NewestPosts() throws Exception {
        var timestamp = OffsetDateTime.parse("2026-01-01T10:00:00Z");
        for (int index = 1; index <= 51; index++) {
            insertPost("Post " + index, "", timestamp.plusMinutes(index));
        }

        mockMvc.perform(get("/api/posts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(50))
                .andExpect(jsonPath("$[0].title").value("Post 51"))
                .andExpect(jsonPath("$[49].title").value("Post 2"));
    }

    @Test
    void returnsRequestedPostAsJson() throws Exception {
        var timestamp = OffsetDateTime.parse("2026-01-01T10:00:00Z");
        insertPost("Another post", "Other body", timestamp);
        Long id = insertPost("Requested post", "Full post body", timestamp);

        mockMvc.perform(get("/api/posts/{id}", id))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.title").value("Requested post"))
                .andExpect(jsonPath("$.body").value("Full post body"))
                .andExpect(jsonPath("$.author").isEmpty())
                .andExpect(jsonPath("$.community").isEmpty())
                .andExpect(jsonPath("$.createdAt").value("2026-01-01T10:00:00Z"));
    }

    @Test
    void feedAndDetailIncludeOnlyPublicAuthorInformation() throws Exception {
        String username = "User_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        Long authorId = jdbcTemplate.queryForObject(
                "INSERT INTO users (username, password_hash) VALUES (?, ?) RETURNING id",
                Long.class, username, "test-only-hash-placeholder");
        Long communityId = jdbcTemplate.queryForObject(
                "INSERT INTO communities (name, title, created_by) VALUES (?, ?, ?) RETURNING id",
                Long.class, username, "Community title", authorId);
        Long postId = jdbcTemplate.queryForObject(
                "INSERT INTO posts (title, author_id, community_id) VALUES (?, ?, ?) RETURNING id",
                Long.class, "An authored post", authorId, communityId);

        mockMvc.perform(get("/api/posts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].community.id").value(communityId))
                .andExpect(jsonPath("$[0].community.name").value(username))
                .andExpect(jsonPath("$[0].author.id").value(authorId))
                .andExpect(jsonPath("$[0].author.username").value(username))
                .andExpect(jsonPath("$[0].author.passwordHash").doesNotExist())
                .andExpect(jsonPath("$[0].author.password_hash").doesNotExist());
        mockMvc.perform(get("/api/posts/{id}", postId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.community.id").value(communityId))
                .andExpect(jsonPath("$.community.name").value(username))
                .andExpect(jsonPath("$.author.id").value(authorId))
                .andExpect(jsonPath("$.author.username").value(username))
                .andExpect(jsonPath("$.author.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.author.password_hash").doesNotExist());
    }

    @Test
    void returnsNotFoundForMissingPost() throws Exception {
        mockMvc.perform(get("/api/posts/1"))
                .andExpect(status().isNotFound())
                .andExpect(content().string(""));
    }

    @Test
    void rejectsNonNumericPostId() throws Exception {
        mockMvc.perform(get("/api/posts/not-a-number"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsPostIdOutsideLongRange() throws Exception {
        mockMvc.perform(get("/api/posts/9223372036854775808"))
                .andExpect(status().isBadRequest());
    }

    private Long insertPost(String title, String body, OffsetDateTime createdAt) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO posts (title, body, created_at) VALUES (?, ?, ?) RETURNING id",
                Long.class, title, body, createdAt);
    }
}
