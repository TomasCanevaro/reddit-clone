CREATE TABLE communities (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(21) NOT NULL,
    title VARCHAR(100) NOT NULL,
    description VARCHAR(500) NOT NULL DEFAULT '',
    created_by BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT communities_name_format CHECK (name ~ '^[A-Za-z0-9_]{3,21}$'),
    CONSTRAINT communities_title_not_blank CHECK (length(trim(title)) > 0),
    CONSTRAINT communities_creator_fk
        FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE RESTRICT
);

CREATE UNIQUE INDEX communities_name_lower_idx ON communities (lower(name));
CREATE INDEX communities_created_by_idx ON communities (created_by);

ALTER TABLE posts
    ADD COLUMN community_id BIGINT,
    ADD CONSTRAINT posts_community_fk
        FOREIGN KEY (community_id) REFERENCES communities (id) ON DELETE RESTRICT;

CREATE INDEX posts_community_created_at_id_idx
    ON posts (community_id, created_at DESC, id DESC);
