package com.eventinvite.api.event;

import com.eventinvite.api.common.ApiException;
import org.springframework.stereotype.Component;

import java.time.Instant;

/** 誰がイベントを見てよいか・変えてよいかの決まり。イベントを読むところは、必ずここを通す */
@Component
public class EventAccess {

    private final EventRepository events;

    public EventAccess(EventRepository events) {
        this.events = events;
    }

    /** 無いイベントと見せられないイベントで、同じ応答にする(招待制のイベントがあることも知らせない) */
    static ApiException notFound() {
        return ApiException.notFound("イベントが見つかりません");
    }

    public Event visible(Long id, String viewerId) {
        Event event = events.findWithHostById(id).orElseThrow(EventAccess::notFound);
        if (event.isInviteOnly() && !event.isHostedBy(viewerId)) {
            throw notFound();
        }
        return event;
    }

    /** 主催者が変えるために、行をロックして読む。中止・終了したイベントは変えられない */
    public Event lockForChange(Long id, String userId) {
        Event event = events.findByIdForUpdate(id).orElseThrow(EventAccess::notFound);
        if (!event.isHostedBy(userId)) {
            throw event.isInviteOnly() ? notFound() : ApiException.forbidden("主催者だけが操作できます");
        }
        if (event.isCancelled()) {
            throw ApiException.conflict("このイベントは中止になっています");
        }
        if (event.isOver(Instant.now())) {
            throw ApiException.conflict("このイベントは終了しています");
        }
        return event;
    }
}
