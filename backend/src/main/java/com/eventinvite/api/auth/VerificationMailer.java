package com.eventinvite.api.auth;

/** メールを届ける。送れなければ ApiException(503)を投げる */
public interface VerificationMailer {

    /** メールアドレスの確認(登録・変更) */
    void send(String to, String link);

    /** パスワードの再設定 */
    void sendPasswordReset(String to, String link);

    /** 参加するイベントの前日のお知らせ。title はイベントの名前 */
    void sendReminder(String to, String title, String text);
}
