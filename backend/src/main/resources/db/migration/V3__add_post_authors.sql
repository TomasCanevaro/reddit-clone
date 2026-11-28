ALTER TABLE posts
    ADD COLUMN author_id BIGINT,
    ADD CONSTRAINT posts_author_fk
        FOREIGN KEY (author_id) REFERENCES users (id) ON DELETE RESTRICT;

CREATE INDEX posts_author_id_idx ON posts (author_id);
