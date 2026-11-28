package com.tomas.redditclone;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class PostOwnershipSchemaTests {

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    void oneUserCanAuthorMultiplePosts() {
        Long authorId = createUser();
        Long firstPost = createPost(authorId);
        createPost(authorId);

        assertEquals(authorId, jdbcTemplate.queryForObject(
                "SELECT author_id FROM posts WHERE id = ?", Long.class, firstPost));
        assertEquals(2, jdbcTemplate.queryForObject(
                "SELECT count(*) FROM posts WHERE author_id = ?", Integer.class, authorId));
    }

    @Test
    void preservesSupportForAuthorlessSamplePosts() {
        Long postId = jdbcTemplate.queryForObject(
                "INSERT INTO posts (title, body) VALUES (?, ?) RETURNING id",
                Long.class, "Sample post", "Existing seed format still works.");

        assertNull(jdbcTemplate.queryForObject(
                "SELECT author_id FROM posts WHERE id = ?", Long.class, postId));
        assertEquals("Existing seed format still works.", jdbcTemplate.queryForObject(
                "SELECT body FROM posts WHERE id = ?", String.class, postId));
    }

    @Test
    void rejectsPostReferencingMissingUser() {
        assertThrows(DataIntegrityViolationException.class, () -> createPost(-1L));
    }

    @Test
    void preventsDeletingUserWhilePostsReferenceThem() {
        Long authorId = createUser();
        createPost(authorId);

        assertThrows(DataIntegrityViolationException.class, () ->
                jdbcTemplate.update("DELETE FROM users WHERE id = ?", authorId));
    }

    private Long createUser() {
        String username = "User_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return jdbcTemplate.queryForObject(
                "INSERT INTO users (username, password_hash) VALUES (?, ?) RETURNING id",
                Long.class, username, "test-only-hash-placeholder");
    }

    private Long createPost(Long authorId) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO posts (title, body, author_id) VALUES (?, ?, ?) RETURNING id",
                Long.class, "Authored post", "A post linked to a user.", authorId);
    }
}
