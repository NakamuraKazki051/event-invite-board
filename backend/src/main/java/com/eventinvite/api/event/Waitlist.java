package com.eventinvite.api.event;

import com.eventinvite.api.notification.Notification;
import com.eventinvite.api.notification.Notifier;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * キャンセル待ちからの繰り上げ。席が空く操作(取り消し・定員を増やす・ブロック・アカウントの削除)のあとに必ず呼ぶ。
 * そうすれば「席が空いているのに待っている人がいる」ことが無く、後から来た人に追い越されない
 */
@Service
public class Waitlist {

    private final WaitlistRepository entries;
    private final ParticipationRepository participations;
    private final EventRepository events;
    private final Notifier notifier;

    public Waitlist(WaitlistRepository entries, ParticipationRepository participations, EventRepository events,
                    Notifier notifier) {
        this.entries = entries;
        this.participations = participations;
        this.events = events;
        this.notifier = notifier;
    }

    /** イベントの行をロックしてから繰り上げる。席を空けた操作を確定したあとに、別のトランザクションで呼ぶ */
    @Transactional
    public void fill(Long eventId) {
        events.findByIdForUpdate(eventId).ifPresent(this::fillLocked);
    }

    /** 呼ぶ側が、トランザクションの最初にイベントの行をロックしていること */
    public void fillLocked(Event event) {
        Instant now = Instant.now();
        // 始まってから急に「参加になりました」と言われても困るので、開始までにする
        if (event.isCancelled() || event.isHidden() || !event.getStartsAt().isAfter(now)) {
            return;
        }
        long waiting = entries.countByEvent(event.getId());
        if (waiting == 0) {
            return;
        }
        long free = event.getCapacity() == null ? waiting : event.getCapacity() - participations.countByEvent(event.getId());
        if (free <= 0) {
            return;
        }
        List<WaitlistEntry> next = entries.findNext(event.getId(), Limit.of((int) Math.min(free, waiting)));
        for (WaitlistEntry entry : next) {
            participations.save(new Participation(event, entry.getUser(), now));
            notifier.toUser(event, Notification.Kind.PROMOTED, entry.getUser());
            notifier.toHost(event, Notification.Kind.JOINED, entry.getUser());
        }
        entries.deleteAll(next);
        entries.flush();
    }
}
