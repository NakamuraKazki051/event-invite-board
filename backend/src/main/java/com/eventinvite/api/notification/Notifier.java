package com.eventinvite.api.notification;

import com.eventinvite.api.event.Event;
import com.eventinvite.api.notification.Notification.Kind;
import com.eventinvite.api.user.RestrictionRepository;
import com.eventinvite.api.user.User;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/** 通知を作る。呼んだ側のトランザクションの中で保存するので、元の操作が失敗すれば通知も残らない */
@Component
public class Notifier {

    static final Duration KEEP = Duration.ofDays(90);

    private final NotificationRepository notifications;
    private final RestrictionRepository restrictions;

    public Notifier(NotificationRepository notifications, RestrictionRepository restrictions) {
        this.notifications = notifications;
        this.restrictions = restrictions;
    }

    /** 参加している人とキャンセル待ちの人の全員に */
    public void toParticipants(Event event, Kind kind) {
        Instant now = Instant.now();
        notifications.saveAll(notifications.findApplicants(event.getId()).stream()
                .map(user -> new Notification(user, kind, event, null, now)).toList());
    }

    /** 1人に */
    public void toUser(Event event, Kind kind, User user) {
        notifications.save(new Notification(user, kind, event, null, Instant.now()));
    }

    /** 主催者に。自分がしたことと、ブロック・ミュートしている人のことは知らせない */
    public void toHost(Event event, Kind kind, User actor) {
        User host = event.getHost();
        if (host.getId().equals(actor.getId()) || restrictions.isHidden(host.getId(), actor.getId())) {
            return;
        }
        // 参加と取り消しを繰り返されても、同じ通知を並べない
        if (kind == Kind.JOINED && notifications.existsUnread(host.getId(), kind, event.getId(), actor.getId())) {
            return;
        }
        notifications.save(new Notification(host, kind, event, actor, Instant.now()));
    }

    /** 古い通知を、1日に1回消す */
    @Scheduled(fixedDelay = 86_400_000, initialDelay = 300_000)
    @Transactional
    public void deleteOld() {
        notifications.deleteBefore(Instant.now().minus(KEEP));
    }
}
