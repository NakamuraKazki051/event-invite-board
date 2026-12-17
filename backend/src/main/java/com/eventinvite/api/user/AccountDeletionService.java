package com.eventinvite.api.user;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * アカウントを、その人が作ったものと一緒に消す。1つのトランザクションで消すので、半分だけ消えた状態にはならない。
 * 新しいテーブルで users を参照するときは ON DELETE CASCADE にするか、ここに消す順番を足す
 */
@Service
public class AccountDeletionService {

    private final UserRepository users;
    private final UserIconRepository icons;

    public AccountDeletionService(UserRepository users, UserIconRepository icons) {
        this.users = users;
        this.icons = icons;
    }

    @Transactional
    public void delete(String userId) {
        icons.deleteById(userId);
        users.deleteById(userId);
        users.flush();
    }
}
