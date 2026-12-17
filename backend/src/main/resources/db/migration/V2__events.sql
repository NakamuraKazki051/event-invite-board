-- イベント。日時は UTC で置き、画面で日本時間にする
-- prefecture・place は会場で開くとき、online_url はオンラインのときだけ入る
-- capacity: 定員。NULL なら決めていない
-- invite_only: 招待リンクを開いた人だけに見せる。invite_code はそのリンクの推測できない部分で、
--   全員に公開へ変えても残す（送ってあるリンクをそのまま使えるように）
-- cancelled_at: 中止した時刻。中止しても行は消さず、「中止」と表示する
-- image_*: 画像の情報。本体はディスクか S3 に置く
CREATE TABLE events (
    id                 BIGINT        NOT NULL AUTO_INCREMENT,
    host_id            VARCHAR(36)   NOT NULL,
    title              VARCHAR(100)  NOT NULL,
    description        VARCHAR(2000) NOT NULL,
    category           VARCHAR(20)   NOT NULL,
    starts_at          DATETIME(6)   NOT NULL,
    ends_at            DATETIME(6)   NOT NULL,
    online             BOOLEAN       NOT NULL,
    prefecture         VARCHAR(10)   NULL,
    place              VARCHAR(200)  NULL,
    online_url         VARCHAR(500)  NULL,
    capacity           INT           NULL,
    invite_only        BOOLEAN       NOT NULL,
    invite_code        VARCHAR(32)   NULL,
    cancelled_at       DATETIME(6)   NULL,
    image_key          VARCHAR(64)   NULL,
    image_content_type VARCHAR(20)   NULL,
    image_width        INT           NULL,
    image_height       INT           NULL,
    created_at         DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_events_invite_code UNIQUE (invite_code),
    CONSTRAINT uk_events_image_key UNIQUE (image_key),
    CONSTRAINT fk_events_host FOREIGN KEY (host_id) REFERENCES users (id) ON DELETE CASCADE
);
CREATE INDEX idx_events_starts_at ON events (starts_at, id);
