-- キャンセル待ち。id の小さい順に繰り上げる
CREATE TABLE waitlist_entries (
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    event_id   BIGINT      NOT NULL,
    user_id    VARCHAR(36) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_waitlist_event_user UNIQUE (event_id, user_id),
    CONSTRAINT fk_waitlist_event FOREIGN KEY (event_id) REFERENCES events (id) ON DELETE CASCADE,
    CONSTRAINT fk_waitlist_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

-- 管理者が非表示にした時刻。NULL なら表示
ALTER TABLE events ADD COLUMN hidden_at DATETIME(6) NULL;
ALTER TABLE comments ADD COLUMN hidden_at DATETIME(6) NULL;

-- 通報。comment_id が NULL ならイベントへの通報。handled_at は管理者が対応した時刻
-- reason: SPAM / INAPPROPRIATE / HARASSMENT / OTHER
CREATE TABLE reports (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    reporter_id VARCHAR(36)  NOT NULL,
    event_id    BIGINT       NOT NULL,
    comment_id  BIGINT       NULL,
    reason      VARCHAR(20)  NOT NULL,
    detail      VARCHAR(500) NULL,
    created_at  DATETIME(6)  NOT NULL,
    handled_at  DATETIME(6)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_reports_reporter FOREIGN KEY (reporter_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_reports_event FOREIGN KEY (event_id) REFERENCES events (id) ON DELETE CASCADE,
    CONSTRAINT fk_reports_comment FOREIGN KEY (comment_id) REFERENCES comments (id) ON DELETE CASCADE
);

-- 前日のお知らせメール。reminded_at は送った（送らなくてよいと決めた）時刻
ALTER TABLE participations ADD COLUMN reminded_at DATETIME(6) NULL;
ALTER TABLE users ADD COLUMN reminder_mail BOOLEAN NOT NULL DEFAULT TRUE;
