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
        return new Post(row.getLong("id"), row.getString("title"), row.getString("body"),
                row.getObject("created_at", OffsetDateTime.class),
                authorId == null ? null : new Post.Author(authorId, row.getString("author_username")));
    };

    private final JdbcTemplate jdbcTemplate;

    public PostRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<Post> findLatest() {
        return jdbcTemplate.query("""
                SELECT p.id, p.title, p.body, p.created_at,
                       u.id AS author_id, u.username AS author_username
                FROM posts p
                LEFT JOIN users u ON u.id = p.author_id
                ORDER BY p.created_at DESC, p.id DESC
                LIMIT 50
                """, POST_MAPPER);
    }

    public Optional<Post> findById(long id) {
        return jdbcTemplate.query("""
                SELECT p.id, p.title, p.body, p.created_at,
                       u.id AS author_id, u.username AS author_username
                FROM posts p
                LEFT JOIN users u ON u.id = p.author_id
                WHERE p.id = ?
                """, POST_MAPPER, id).stream().findFirst();
    }

    public long create(String title, String body, long authorId) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO posts (title, body, author_id)
                VALUES (?, ?, ?)
                RETURNING id
                """, Long.class, title, body, authorId);
    }
}
