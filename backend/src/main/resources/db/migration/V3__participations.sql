-- 参加表明。取り消すと行を消す。id の順が申し込みの順になる
CREATE TABLE participations (
    id        BIGINT      NOT NULL AUTO_INCREMENT,
    event_id  BIGINT      NOT NULL,
    user_id   VARCHAR(36) NOT NULL,
    joined_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_participations_event_user UNIQUE (event_id, user_id),
    CONSTRAINT fk_participations_event FOREIGN KEY (event_id) REFERENCES events (id) ON DELETE CASCADE,
    CONSTRAINT fk_participations_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);
