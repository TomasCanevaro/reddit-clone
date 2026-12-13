package com.tomas.redditclone;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class CommunitiesSchemaTests {

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    void storesCommunityMetadataAndCreatorWithGeneratedIdAndTimestamp() {
        Long creatorId = createUser();
        String name = uniqueName();
        Long id = createCommunity(name, creatorId);

        assertNotNull(id);
        assertTrue(id > 0);
        assertEquals(name, jdbcTemplate.queryForObject(
                "SELECT name FROM communities WHERE id = ?", String.class, id));
        assertEquals("Learning together", jdbcTemplate.queryForObject(
                "SELECT title FROM communities WHERE id = ?", String.class, id));
        assertEquals("", jdbcTemplate.queryForObject(
                "SELECT description FROM communities WHERE id = ?", String.class, id));
        assertEquals(creatorId, jdbcTemplate.queryForObject(
                "SELECT created_by FROM communities WHERE id = ?", Long.class, id));
        assertNotNull(jdbcTemplate.queryForObject(
                "SELECT created_at FROM communities WHERE id = ?", OffsetDateTime.class, id));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void rejectsDuplicateCommunityNamesIncludingCaseDifferences(boolean differentCase) {
        Long creatorId = createUser();
        String name = uniqueName();
        createCommunity(name, creatorId);
        String duplicate = differentCase ? name.toUpperCase(Locale.ROOT) : name;
        assertThrows(DataIntegrityViolationException.class, () -> createCommunity(duplicate, creatorId));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "ab", "abcdefghijklmnopqrstuv", "has space", "has-hyphen", "café"})
    void rejectsInvalidCommunityNames(String name) {
        Long creatorId = createUser();
        assertThrows(DataIntegrityViolationException.class, () -> createCommunity(name, creatorId));
    }

    @Test
    void rejectsBlankDisplayTitle() {
        Long creatorId = createUser();
        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "INSERT INTO communities (name, title, created_by) VALUES (?, ?, ?)",
                uniqueName(), "   ", creatorId));
    }

    @Test
    void rejectsMissingCreator() {
        assertThrows(DataIntegrityViolationException.class, () -> createCommunity(uniqueName(), -1L));
    }

    @Test
    void preventsDeletingReferencedCreator() {
        Long creatorId = createUser();
        createCommunity(uniqueName(), creatorId);
        assertThrows(DataIntegrityViolationException.class, () ->
                jdbcTemplate.update("DELETE FROM users WHERE id = ?", creatorId));
    }

    @Test
    void communityCanContainMultiplePosts() {
        Long communityId = createCommunity(uniqueName(), createUser());
        Long postId = createPost(communityId);
        createPost(communityId);

        assertEquals(communityId, jdbcTemplate.queryForObject(
                "SELECT community_id FROM posts WHERE id = ?", Long.class, postId));
        assertEquals(2, jdbcTemplate.queryForObject(
                "SELECT count(*) FROM posts WHERE community_id = ?", Integer.class, communityId));
    }

    @Test
    void rejectsPostReferencingMissingCommunity() {
        assertThrows(DataIntegrityViolationException.class, () -> createPost(-1L));
    }

    @Test
    void preservesPostsWithoutACommunityDuringTheTransition() {
        Long id = jdbcTemplate.queryForObject(
                "INSERT INTO posts (title) VALUES (?) RETURNING id", Long.class, "Legacy post");
        assertNull(jdbcTemplate.queryForObject(
                "SELECT community_id FROM posts WHERE id = ?", Long.class, id));
    }

    @Test
    void preventsDeletingCommunityWhilePostsReferenceIt() {
        Long communityId = createCommunity(uniqueName(), createUser());
        createPost(communityId);
        assertThrows(DataIntegrityViolationException.class, () ->
                jdbcTemplate.update("DELETE FROM communities WHERE id = ?", communityId));
    }

    private Long createCommunity(String name, Long creatorId) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO communities (name, title, created_by) VALUES (?, ?, ?) RETURNING id",
                Long.class, name, "Learning together", creatorId);
    }

    private Long createPost(Long communityId) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO posts (title, community_id) VALUES (?, ?) RETURNING id",
                Long.class, "A community post", communityId);
    }

    private Long createUser() {
        return jdbcTemplate.queryForObject(
                "INSERT INTO users (username, password_hash) VALUES (?, ?) RETURNING id",
                Long.class, uniqueName(), "test-only-hash-placeholder");
    }

    private String uniqueName() {
        return "comm_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }
}
