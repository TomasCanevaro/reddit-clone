package com.tomas.redditclone.communities;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class CommunityRepository {

    private static final RowMapper<Community> COMMUNITY_MAPPER = (row, rowNumber) -> new Community(
            row.getLong("id"), row.getString("name"), row.getString("title"),
            row.getString("description"), row.getObject("created_at", OffsetDateTime.class));

    private final JdbcTemplate jdbcTemplate;

    public CommunityRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<Community> findAll() {
        return jdbcTemplate.query("""
                SELECT id, name, title, description, created_at
                FROM communities
                ORDER BY lower(name)
                LIMIT 50
                """, COMMUNITY_MAPPER);
    }

    public Optional<Community> findByName(String name) {
        return jdbcTemplate.query("""
                SELECT id, name, title, description, created_at
                FROM communities
                WHERE lower(name) = lower(?)
                """, COMMUNITY_MAPPER, name).stream().findFirst();
    }

    public Optional<Community> create(String name, String title, String description, long creatorId) {
        return jdbcTemplate.query("""
                INSERT INTO communities (name, title, description, created_by)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (lower(name)) DO NOTHING
                RETURNING id, name, title, description, created_at
                """, COMMUNITY_MAPPER, name, title, description, creatorId).stream().findFirst();
    }
}
