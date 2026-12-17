import { Link } from "react-router";
import type { EventSummary } from "../api-schema";
import { CATEGORIES, groupByDay, isOver, japanDate, placeText, timeRange } from "../events";

/** 日付ごとにまとめたイベントの一覧 */
export function EventList({ events }: { events: EventSummary[] }) {
  return groupByDay(events).map(({ day, items }) => {
    const { shortDay, weekday } = japanDate(items[0].startsAt);
    return (
      <section className="day" key={day}>
        <h2 className="day-date">
          <b>{shortDay}</b>
          <span>{weekday}曜日</span>
        </h2>
        <ul className="notices">
          {items.map((event) => (
            <EventItem key={event.id} event={event} />
          ))}
        </ul>
      </section>
    );
  });
}

function EventItem({ event }: { event: EventSummary }) {
  return (
    <li className={event.cancelled ? "notice off" : "notice"}>
      <div>
        <h3>
          <Link to={`/events/${event.id}`}>{event.title}</Link>
        </h3>
        <div className="facts">
          <span className="time">{timeRange(event)}</span>
          <span>{placeText(event)}</span>
        </div>
        <div className="facts">
          {event.inviteOnly && <span className="state invite">招待制</span>}
          <span>{CATEGORIES[event.category]}</span>
          {event.cancelled ? (
            <span className="state cancelled">中止</span>
          ) : isOver(event) ? (
            <span>終了</span>
          ) : (
            event.capacity !== null && <span>定員{event.capacity}人</span>
          )}
          {event.hosting && <span className="state">主催</span>}
        </div>
      </div>
      {event.imageUrl && <img className="thumb" src={event.imageUrl} alt="" loading="lazy" />}
    </li>
  );
}
