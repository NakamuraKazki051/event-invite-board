-- 気になる
CREATE TABLE bookmarks (
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    event_id   BIGINT      NOT NULL,
    user_id    VARCHAR(36) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_bookmarks_event_user UNIQUE (event_id, user_id),
    CONSTRAINT fk_bookmarks_event FOREIGN KEY (event_id) REFERENCES events (id) ON DELETE CASCADE,
    CONSTRAINT fk_bookmarks_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

-- 通知。user_id の人に届く。actor_id は参加・コメントをした人（変更・中止では NULL）
-- kind: EVENT_CHANGED / EVENT_CANCELLED / JOINED / COMMENTED
CREATE TABLE notifications (
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    user_id    VARCHAR(36) NOT NULL,
    kind       VARCHAR(30) NOT NULL,
    event_id   BIGINT      NOT NULL,
    actor_id   VARCHAR(36) NULL,
    created_at DATETIME(6) NOT NULL,
    read_at    DATETIME(6) NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_notifications_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_notifications_event FOREIGN KEY (event_id) REFERENCES events (id) ON DELETE CASCADE,
    CONSTRAINT fk_notifications_actor FOREIGN KEY (actor_id) REFERENCES users (id) ON DELETE CASCADE
);
CREATE INDEX idx_notifications_created_at ON notifications (created_at);
