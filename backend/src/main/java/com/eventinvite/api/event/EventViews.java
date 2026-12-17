package com.eventinvite.api.event;

import com.eventinvite.api.event.EventDtos.EventPage;
import com.eventinvite.api.event.EventDtos.EventResponse;
import com.eventinvite.api.event.EventDtos.EventSummary;
import com.eventinvite.api.event.EventDtos.ViewerState;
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
    private final BookmarkRepository bookmarks;
    private final WaitlistRepository waitlist;

    public EventViews(EventRepository events, ParticipationRepository participations, BookmarkRepository bookmarks,
                      WaitlistRepository waitlist) {
        this.events = events;
        this.participations = participations;
        this.bookmarks = bookmarks;
        this.waitlist = waitlist;
    }

    /** viewerId は見ている人。ログインしていなければ null */
    EventResponse response(Event event, String viewerId) {
        return EventResponse.from(event, viewerId, states(List.of(event.getId()), viewerId).get(event.getId()),
                waitlist.countByEvent(event.getId()), viewerId == null ? 0 : waitlist.findPosition(event.getId(), viewerId));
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

    /** 条件に合うイベントを、開始の近い順に max 件まで */
    List<EventSummary> first(Specification<Event> matching, int max, String viewerId) {
        return summaries(events.findBy(matching, query -> query.sortBy(Sort.by("startsAt", "id")).limit(max).all()), viewerId);
    }

    private List<EventSummary> summaries(List<Event> page, String viewerId) {
        Map<Long, ViewerState> states = states(page.stream().map(Event::getId).toList(), viewerId);
        return page.stream().map(e -> EventSummary.from(e, viewerId, states.get(e.getId()))).toList();
    }

    /** イベントごとに問い合わせず、まとめて数える */
    private Map<Long, ViewerState> states(List<Long> ids, String viewerId) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, Long> counts = participations.countByEvents(ids).stream()
                .collect(Collectors.toMap(ParticipationRepository.EventCount::eventId, ParticipationRepository.EventCount::count));
        Set<Long> joined = viewerId == null ? Set.of() : participations.findJoinedEventIds(viewerId, ids);
        Set<Long> bookmarked = viewerId == null ? Set.of() : bookmarks.findBookmarkedEventIds(viewerId, ids);
        Set<Long> waiting = viewerId == null ? Set.of() : waitlist.findWaitingEventIds(viewerId, ids);
        return ids.stream().collect(Collectors.toMap(id -> id,
                id -> new ViewerState(counts.getOrDefault(id, 0L), joined.contains(id), waiting.contains(id),
                        bookmarked.contains(id))));
    }
}
