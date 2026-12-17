CREATE TABLE comments (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    event_id   BIGINT       NOT NULL,
    user_id    VARCHAR(36)  NOT NULL,
    body       VARCHAR(500) NOT NULL,
    created_at DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_comments_event FOREIGN KEY (event_id) REFERENCES events (id) ON DELETE CASCADE,
    CONSTRAINT fk_comments_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

-- ブロックとミュート。owner_id の人が target_id の人に付ける
-- kind: BLOCK / MUTE
CREATE TABLE restrictions (
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    owner_id   VARCHAR(36) NOT NULL,
    target_id  VARCHAR(36) NOT NULL,
    kind       VARCHAR(10) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_restrictions UNIQUE (owner_id, target_id, kind),
    CONSTRAINT fk_restrictions_owner FOREIGN KEY (owner_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_restrictions_target FOREIGN KEY (target_id) REFERENCES users (id) ON DELETE CASCADE
);
