import { useEffect, useState } from "react";
import { Link, useSearchParams } from "react-router";
import { api, errorMessage } from "../api";
import type { EventSummary } from "../api-schema";
import { useAuth } from "../auth";
import { EventList } from "../components/EventList";
import { groupByDay, japanDate, monthDays, shiftMonth } from "../events";

/** 1か月のカレンダー。月・日・「自分のイベントだけ」は URL に持つので、戻るボタンでそのまま戻れる */
export function CalendarPage() {
  const { me } = useAuth();
  const [params, setParams] = useSearchParams();
  const [today] = useState(() => japanDate(new Date().toISOString()).day);
  const asked = params.get("month") ?? "";
  const month = /^\d{4}-(0[1-9]|1[0-2])$/.test(asked) ? asked : today.slice(0, 7);
  const mine = me !== null && params.get("mine") === "true";
  const selected = params.get("day");
  const [events, setEvents] = useState<EventSummary[] | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let stale = false;
    setEvents(null);
    setError(null);
    api<EventSummary[]>(`/api/calendar?month=${month}&mine=${mine}`)
      .then((found) => !stale && setEvents(found))
      .catch((e) => !stale && setError(errorMessage(e)));
    return () => {
      stale = true;
    };
  }, [month, mine, me?.id]);

  const go = (change: Record<string, string | null>) =>
    setParams(
      (prev) => {
        const next = new URLSearchParams(prev);
        for (const [name, value] of Object.entries(change)) {
          if (value) next.set(name, value);
          else next.delete(name);
        }
        return next;
      },
      { replace: true },
    );
  const move = (by: number) => go({ month: shiftMonth(month, by), day: null });

  const byDay = new Map(groupByDay(events ?? []).map(({ day, items }) => [day, items]));
  const { blanks, days } = monthDays(month);
  const rest = (7 - ((blanks + days.length) % 7)) % 7;
  const [year, monthNumber] = month.split("-").map(Number);
  const shown = selected ? (byDay.get(selected) ?? []) : (events ?? []);

  return (
    <>
      <h1>
        {year}年{monthNumber}月のイベント
      </h1>
      <div className="calendar-bar">
        <button type="button" className="button" onClick={() => move(-1)}>
          前の月
        </button>
        <button type="button" className="button" onClick={() => move(1)}>
          次の月
        </button>
        {month !== today.slice(0, 7) && (
          <button type="button" className="text-button" onClick={() => go({ month: null, day: null })}>
            今月へ
          </button>
        )}
        {me && (
          <label className="past-toggle">
            <input type="checkbox" checked={mine} onChange={(e) => go({ mine: e.target.checked ? "true" : null, day: null })} />
            参加・主催するものだけ
          </label>
        )}
        <Link to="/">一覧で見る</Link>
      </div>
      <div className="calendar" role="group" aria-label="カレンダー">
        {[..."日月火水木金土"].map((w) => (
          <div className="calendar-weekday" key={w}>
            {w}
          </div>
        ))}
        {blanks > 0 && <div style={{ gridColumn: `span ${blanks}` }} />}
        {days.map((day) => {
          const items = byDay.get(day) ?? [];
          const date = Number(day.slice(8));
          return (
            <button
              type="button"
              key={day}
              className={day === today ? "calendar-day today" : "calendar-day"}
              disabled={items.length === 0}
              aria-pressed={selected === day}
              aria-label={`${monthNumber}月${date}日 ${items.length}件`}
              onClick={() => go({ day: selected === day ? null : day })}
            >
              <b>{date}</b>
              {items.slice(0, 2).map((event) => (
                <span className={event.cancelled ? "calendar-title off" : "calendar-title"} key={event.id}>
                  {event.title}
                </span>
              ))}
              {items.length > 2 && <span className="calendar-title muted">ほか{items.length - 2}件</span>}
              {items.length > 0 && <span className="calendar-count">{items.length}件</span>}
            </button>
          );
        })}
        {rest > 0 && <div style={{ gridColumn: `span ${rest}` }} />}
      </div>
      {error && <p className="error">{error}</p>}
      {selected && (
        <p className="result-line">
          選んだ日だけを表示中
          <button type="button" className="text-button" onClick={() => go({ day: null })}>
            月全体に戻す
          </button>
        </p>
      )}
      {events && shown.length === 0 && (
        <div className="empty">
          <p>{mine ? "参加・主催するイベントはありません。" : "イベントはありません。"}</p>
        </div>
      )}
      <EventList events={shown} />
    </>
  );
}
