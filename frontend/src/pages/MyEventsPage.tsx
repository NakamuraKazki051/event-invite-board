import { useState } from "react";
import { Link, NavLink } from "react-router";
import { useMe } from "../auth";
import { PagedEvents, usePagedEvents } from "../components/PagedEvents";

/** マイページ。参加するイベント(/me/events)と、主催するイベント(/me/events/hosting) */
export function MyEventsPage({ hosting }: { hosting: boolean }) {
  const [past, setPast] = useState(false);
  const list = usePagedEvents("/api/me/events", new URLSearchParams({ hosting: `${hosting}`, past: `${past}` }).toString(), useMe().id);
  const what = hosting ? "主催" : "参加";

  return (
    <>
      <h1>マイページ</h1>
      <nav className="tabs" aria-label="イベントの種類">
        <NavLink to="/me/events" end>
          参加するイベント
        </NavLink>
        <NavLink to="/me/events/hosting">主催するイベント</NavLink>
      </nav>
      <label className="past-toggle">
        <input type="checkbox" checked={past} onChange={(e) => setPast(e.target.checked)} />
        終わったイベントを見る
      </label>
      <PagedEvents
        list={list}
        empty={
          past ? (
            <p>{what}したイベントで、終わったものはありません。</p>
          ) : hosting ? (
            <>
              <p>主催するイベントはまだありません。</p>
              <Link className="button" to="/events/new">
                イベントを投稿する
              </Link>
            </>
          ) : (
            <>
              <p>参加するイベントはまだありません。</p>
              <Link className="button" to="/">
                イベントを探す
              </Link>
            </>
          )
        }
      />
    </>
  );
}
