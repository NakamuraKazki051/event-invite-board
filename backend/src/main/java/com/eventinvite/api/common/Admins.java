package com.eventinvite.api.common;

import com.eventinvite.api.user.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 管理者(通報を見て対応する人)。設定 app.admin.emails(環境変数 ADMIN_EMAILS、カンマ区切りのメールアドレス)で決める。
 * メールアドレスは確認が済むまでログインにも使えないので、ほかの人が名乗ることはできない。
 * 画面から管理者を増やす仕組みは作らない(乗っ取られたアカウントが管理者を増やせないように)
 */
@Component
public class Admins {

    private final Set<String> emails;
    private final UserRepository users;

    public Admins(@Value("${app.admin.emails:}") String emails, UserRepository users) {
        this.emails = Arrays.stream(emails.split(","))
                .map(email -> email.strip().toLowerCase(Locale.ROOT))
                .filter(email -> !email.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
        this.users = users;
    }

    public boolean isAdmin(String userId) {
        return !emails.isEmpty() && userId != null && users.findById(userId)
                .map(user -> user.isEmailVerified() && emails.contains(user.getEmail().toLowerCase(Locale.ROOT)))
                .orElse(false);
    }

    /** 管理者でなければ 404(管理者の API があることも知らせない) */
    public void require(String userId) {
        if (!isAdmin(userId)) {
            throw ApiException.notFound("見つかりません");
        }
    }
}
