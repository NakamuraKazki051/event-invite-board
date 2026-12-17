package com.eventinvite.api.event;

import com.eventinvite.api.event.EventDtos.EventPage;
import com.eventinvite.api.event.EventDtos.EventResponse;
import com.eventinvite.api.event.EventDtos.EventSummary;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** イベントを、参加人数と「自分が参加しているか」を付けて API の応答にする */
@Component
public class EventViews {

    static final int PAGE_SIZE = 20;

    private final EventRepository events;
    private final ParticipationRepository participations;

    public EventViews(EventRepository events, ParticipationRepository participations) {
        this.events = events;
        this.participations = participations;
    }

    /** viewerId は見ている人。ログインしていなければ null */
    EventResponse response(Event event, String viewerId) {
        boolean joined = viewerId != null && participations.isJoined(event.getId(), viewerId);
        return EventResponse.from(event, viewerId, participations.countByEvent(event.getId()), joined);
    }

    /** 条件に合うイベントを1ページ分。newestFirst なら開始の遅い順 */
    EventPage page(Specification<Event> matching, String cursor, boolean newestFirst, String viewerId) {
        Sort sort = Sort.by(newestFirst ? Sort.Direction.DESC : Sort.Direction.ASC, "startsAt", "id");
        // 続きがあるか分かるよう、1件多く読む
        List<Event> found = events.findBy(matching.and(EventCursor.parse(cursor).after(newestFirst)),
                query -> query.sortBy(sort).limit(PAGE_SIZE + 1).all());
        List<Event> page = found.subList(0, Math.min(found.size(), PAGE_SIZE));
        return new EventPage(summaries(page, viewerId),
                found.size() > PAGE_SIZE ? EventCursor.of(page.getLast()).toString() : null, events.count(matching));
    }

    private List<EventSummary> summaries(List<Event> page, String viewerId) {
        if (page.isEmpty()) {
            return List.of();
        }
        List<Long> ids = page.stream().map(Event::getId).toList();
        Map<Long, Long> counts = participations.countByEvents(ids).stream()
                .collect(Collectors.toMap(ParticipationRepository.EventCount::eventId, ParticipationRepository.EventCount::count));
        Set<Long> joined = viewerId == null ? Set.of() : participations.findJoinedEventIds(viewerId, ids);
        return page.stream().map(e -> EventSummary.from(e, viewerId, counts.getOrDefault(e.getId(), 0L),
                joined.contains(e.getId()))).toList();
    }
}
