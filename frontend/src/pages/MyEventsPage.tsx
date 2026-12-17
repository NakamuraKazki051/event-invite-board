import { useState } from "react";
import { Link, NavLink } from "react-router";
import { useMe } from "../auth";
import { PagedEvents, usePagedEvents } from "../components/PagedEvents";

export type MyEventKind = "JOINED" | "HOSTING" | "BOOKMARKED";

const TEXTS: Record<MyEventKind, { none: string; nonePast: string; to: string; link: string }> = {
  JOINED: {
    none: "参加するイベントはまだありません。",
    nonePast: "参加したイベントで、終わったものはありません。",
    to: "/",
    link: "イベントを探す",
  },
  HOSTING: {
    none: "主催するイベントはまだありません。",
    nonePast: "主催したイベントで、終わったものはありません。",
    to: "/events/new",
    link: "イベントを投稿する",
  },
  BOOKMARKED: {
    none: "「気になる」に入れたイベントはまだありません。",
    nonePast: "「気になる」に入れたイベントで、終わったものはありません。",
    to: "/",
    link: "イベントを探す",
  },
};

/** マイページ。参加する(/me/events)・主催する(/me/events/hosting)・気になる(/me/events/bookmarks)イベント */
export function MyEventsPage({ kind }: { kind: MyEventKind }) {
  const [past, setPast] = useState(false);
  const list = usePagedEvents("/api/me/events", new URLSearchParams({ kind, past: `${past}` }).toString(), useMe().id);
  const text = TEXTS[kind];

  return (
    <>
      <h1>マイページ</h1>
      <nav className="tabs" aria-label="イベントの種類">
        <NavLink to="/me/events" end>
          参加する
        </NavLink>
        <NavLink to="/me/events/hosting">主催する</NavLink>
        <NavLink to="/me/events/bookmarks">気になる</NavLink>
      </nav>
      <label className="past-toggle">
        <input type="checkbox" checked={past} onChange={(e) => setPast(e.target.checked)} />
        終わったイベントを見る
      </label>
      <PagedEvents
        list={list}
        empty={
          past ? (
            <p>{text.nonePast}</p>
          ) : (
            <>
              <p>{text.none}</p>
              <Link className="button" to={text.to}>
                {text.link}
              </Link>
            </>
          )
        }
      />
    </>
  );
}
