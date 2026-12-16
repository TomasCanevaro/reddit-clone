package com.tomas.redditclone.posts;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class PostRepository {

    private static final RowMapper<Post> POST_MAPPER = (row, rowNumber) -> {
        Long authorId = row.getObject("author_id", Long.class);
        Long communityId = row.getObject("community_id", Long.class);
        return new Post(row.getLong("id"), row.getString("title"), row.getString("body"),
                row.getObject("created_at", OffsetDateTime.class),
                authorId == null ? null : new Post.Author(authorId, row.getString("author_username")),
                communityId == null ? null : new Post.Community(communityId, row.getString("community_name")));
    };

    private final JdbcTemplate jdbcTemplate;

    public PostRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<Post> findLatest() {
        return jdbcTemplate.query("""
                SELECT p.id, p.title, p.body, p.created_at,
                       u.id AS author_id, u.username AS author_username,
                       c.id AS community_id, c.name AS community_name
                FROM posts p
                LEFT JOIN users u ON u.id = p.author_id
                LEFT JOIN communities c ON c.id = p.community_id
                ORDER BY p.created_at DESC, p.id DESC
                LIMIT 50
                """, POST_MAPPER);
    }

    public Optional<Post> findById(long id) {
        return jdbcTemplate.query("""
                SELECT p.id, p.title, p.body, p.created_at,
                       u.id AS author_id, u.username AS author_username,
                       c.id AS community_id, c.name AS community_name
                FROM posts p
                LEFT JOIN users u ON u.id = p.author_id
                LEFT JOIN communities c ON c.id = p.community_id
                WHERE p.id = ?
                """, POST_MAPPER, id).stream().findFirst();
    }

    public List<Post> findLatestInCommunity(long communityId) {
        return jdbcTemplate.query("""
                SELECT p.id, p.title, p.body, p.created_at,
                       u.id AS author_id, u.username AS author_username,
                       c.id AS community_id, c.name AS community_name
                FROM posts p
                LEFT JOIN users u ON u.id = p.author_id
                LEFT JOIN communities c ON c.id = p.community_id
                WHERE p.community_id = ?
                ORDER BY p.created_at DESC, p.id DESC
                LIMIT 50
                """, POST_MAPPER, communityId);
    }

    public Optional<Long> create(String title, String body, long authorId, long communityId) {
        return jdbcTemplate.query("""
                INSERT INTO posts (title, body, author_id, community_id)
                SELECT ?, ?, ?, c.id FROM communities c WHERE c.id = ?
                RETURNING id
                """, (row, rowNumber) -> row.getLong("id"), title, body, authorId, communityId)
                .stream().findFirst();
    }
}
