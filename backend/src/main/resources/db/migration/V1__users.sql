-- ユーザーとログイン。ログインの仕組みは RaiseLine から写した
-- テーブルを変えるときは、このファイルは直さず V2__〜.sql を足す

-- email_verified_at: メールアドレスを確認した時刻。確認が済むまで NULL で、ログインできない
-- totp_secret: 2段階認証の鍵（Base32）。NULL なら無効。totp_pending_secret は設定中の鍵、
--   totp_last_step は最後に使えたコードの時間枠（同じコードをもう一度使えないようにする）
-- bio: 自己紹介。画面の1文字は絵文字だと何文字分にもなるので、200字より長い列にする
-- token_version: ログインの JWT の世代。パスワードを変えると進み、それまでの JWT がすべて使えなくなる
CREATE TABLE users (
    id                VARCHAR(36)  NOT NULL,
    email             VARCHAR(255) NOT NULL,
    password_hash     VARCHAR(255) NOT NULL,
    display_name      VARCHAR(50)  NOT NULL,
    bio               VARCHAR(4000) NULL,
    icon_updated_at   DATETIME(6)  NULL,
    created_at        DATETIME(6)  NOT NULL,
    email_verified_at DATETIME(6)  NULL,
    token_version     INT          NOT NULL DEFAULT 0,
    totp_secret         VARCHAR(64) NULL,
    totp_pending_secret VARCHAR(64) NULL,
    totp_last_step      BIGINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_users_email UNIQUE (email)
);

-- アイコン画像（1MB まで）。ユーザー1人に1つ
-- data の型は MySQL では MEDIUMBLOB、テストの H2 では VARBINARY。application.yml で決める
CREATE TABLE user_icons (
    user_id      VARCHAR(36)  NOT NULL,
    content_type VARCHAR(20)  NOT NULL,
    data         ${icon_data_type} NOT NULL,
    updated_at   DATETIME(6)  NOT NULL,
    PRIMARY KEY (user_id),
    CONSTRAINT fk_user_icons_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

-- メールアドレスの確認リンク。リンクそのものは残さず SHA-256 だけを置く（DB が漏れてもリンクを作れない）。24時間で切れる
CREATE TABLE email_verifications (
    token_hash VARCHAR(64)  NOT NULL,
    user_id    VARCHAR(36)  NOT NULL,
    email      VARCHAR(255) NOT NULL,
    expires_at DATETIME(6)  NOT NULL,
    PRIMARY KEY (token_hash),
    CONSTRAINT fk_email_verifications_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);
CREATE INDEX idx_email_verifications_user ON email_verifications (user_id);

-- パスワードの再設定リンク。確認リンクと同じくハッシュだけを置く。1時間で切れる
CREATE TABLE password_resets (
    token_hash VARCHAR(64) NOT NULL,
    user_id    VARCHAR(36) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    PRIMARY KEY (token_hash),
    CONSTRAINT fk_password_resets_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);
CREATE INDEX idx_password_resets_user ON password_resets (user_id);

-- ログアウトしたログイン（JWT の sid）。期限前の JWT でも断るために使う。期限を過ぎた行は消してよい
CREATE TABLE revoked_sessions (
    session_id VARCHAR(36) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    PRIMARY KEY (session_id)
);
CREATE INDEX idx_revoked_sessions_expires_at ON revoked_sessions (expires_at);

-- リフレッシュトークン。アクセストークン（JWT、15分）が切れたら、これと引き換えに作り直す。SHA-256 だけを置く。
-- 使うたびに新しいものと取り替え、使ったものは used_at を入れて期限まで残す。
-- 同じものがもう一度使われたら盗まれたとみなし、そのログイン（session_id）ごと無効にする
CREATE TABLE refresh_tokens (
    token_hash    VARCHAR(64) NOT NULL,
    session_id    VARCHAR(36) NOT NULL,
    user_id       VARCHAR(36) NOT NULL,
    token_version INT         NOT NULL,
    expires_at    DATETIME(6) NOT NULL,
    used_at       DATETIME(6) NULL,
    PRIMARY KEY (token_hash),
    CONSTRAINT fk_refresh_tokens_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);
CREATE INDEX idx_refresh_tokens_session ON refresh_tokens (session_id);
CREATE INDEX idx_refresh_tokens_expires_at ON refresh_tokens (expires_at);

-- ログイン中の端末の一覧。1回のログイン（JWT の sid）につき1行。
-- 設定画面に「どの端末で・いつログインし・最後にいつ使ったか」を出し、選んだ端末だけログアウトできるようにする。
-- user_agent はブラウザが送ってくる User-Agent（255字まで）。画面には「Chrome（Windows）」のようにまとめて出す。IP アドレスは置かない
-- token_version は作ったときの users.token_version。パスワードを変えると合わなくなり、一覧から外れる
-- expires_at はリフレッシュトークンの期限（使うたびに延びる）。過ぎたらもうログインしていない
CREATE TABLE user_sessions (
    id            VARCHAR(36)  NOT NULL,
    user_id       VARCHAR(36)  NOT NULL,
    token_version INT          NOT NULL,
    user_agent    VARCHAR(255) NULL,
    created_at    DATETIME(6)  NOT NULL,
    last_used_at  DATETIME(6)  NOT NULL,
    expires_at    DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_user_sessions_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);
CREATE INDEX idx_user_sessions_user ON user_sessions (user_id, last_used_at);
CREATE INDEX idx_user_sessions_expires_at ON user_sessions (expires_at);

-- リカバリーコード（スマホをなくしたとき用）。SHA-256 で持つ。使ったら used_at を入れる
CREATE TABLE recovery_codes (
    id        BIGINT      NOT NULL AUTO_INCREMENT,
    user_id   VARCHAR(36) NOT NULL,
    code_hash VARCHAR(64) NOT NULL,
    used_at   DATETIME(6) NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_recovery_codes_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);
CREATE INDEX idx_recovery_codes_user ON recovery_codes (user_id);
