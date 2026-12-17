package com.eventinvite.api.user;

import com.eventinvite.api.event.EventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * アカウントを、その人が作ったものと一緒に消す。1つのトランザクションで消すので、半分だけ消えた状態にはならない。
 * 新しいテーブルで users を参照するときは ON DELETE CASCADE にするか、ここに消す順番を足す
 */
@Service
public class AccountDeletionService {

    private final UserRepository users;
    private final UserIconRepository icons;
    private final EventRepository events;

    public AccountDeletionService(UserRepository users, UserIconRepository icons, EventRepository events) {
        this.users = users;
        this.icons = icons;
        this.events = events;
    }

    /** 主催していたイベントの画像の名前を返す。DB から消え終わってから、呼んだ側が置き場所からも消す */
    @Transactional
    public List<String> delete(String userId) {
        List<String> imageKeys = events.findImageKeysByHostId(userId);
        icons.deleteById(userId);
        users.deleteById(userId);
        users.flush();
        return imageKeys;
    }
}
