package com.eventinvite.api.user;

import com.eventinvite.api.event.EventRepository;
import com.eventinvite.api.event.ParticipationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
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
    private final ParticipationRepository participations;

    public AccountDeletionService(UserRepository users, UserIconRepository icons, EventRepository events,
                                  ParticipationRepository participations) {
        this.users = users;
        this.icons = icons;
        this.events = events;
        this.participations = participations;
    }

    /** 消し終わって確定したあとに、呼んだ側がすること: 画像を置き場所から消す、空いた席に次の人を入れる */
    public record Deleted(List<String> imageKeys, List<Long> freedEventIds) {
    }

    @Transactional
    public Deleted delete(String userId) {
        List<String> imageKeys = events.findImageKeysByHostId(userId);
        List<Long> freed = participations.findUpcomingEventIds(userId, Instant.now());
        icons.deleteById(userId);
        users.deleteById(userId);
        users.flush();
        return new Deleted(imageKeys, freed);
    }
}
