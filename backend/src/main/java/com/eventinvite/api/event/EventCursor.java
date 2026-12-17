package com.eventinvite.api.event;

import com.eventinvite.api.common.ApiException;
import jakarta.persistence.criteria.Path;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;

/**
 * 続きの目印。開始が同じイベントが抜けないよう、開始日時と ID の組にする。
 * startsAt が null なら先頭から
 */
record EventCursor(Instant startsAt, long id) {

    static EventCursor parse(String value) {
        if (value == null) {
            return new EventCursor(null, 0);
        }
        try {
            String[] parts = value.split("_", 2);
            return new EventCursor(Instant.ofEpochSecond(Long.parseLong(parts[0])), Long.parseLong(parts[1]));
        } catch (RuntimeException e) {
            throw ApiException.badRequest("cursor が不正です");
        }
    }

    static EventCursor of(Event event) {
        return new EventCursor(event.getStartsAt(), event.getId());
    }

    @Override
    public String toString() {
        return startsAt.getEpochSecond() + "_" + id;
    }

    /** この目印より後ろ。newestFirst なら、開始の遅い順に並べたときの後ろ */
    Specification<Event> after(boolean newestFirst) {
        return (event, query, cb) -> {
            if (startsAt == null) {
                return cb.conjunction();
            }
            Path<Instant> start = event.get("startsAt");
            Path<Long> eventId = event.get("id");
            return cb.or(newestFirst ? cb.lessThan(start, startsAt) : cb.greaterThan(start, startsAt),
                    cb.and(cb.equal(start, startsAt), newestFirst ? cb.lessThan(eventId, id) : cb.greaterThan(eventId, id)));
        };
    }
}
