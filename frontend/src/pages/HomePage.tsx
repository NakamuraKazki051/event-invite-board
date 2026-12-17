import { useEffect, useState } from "react";
import { useSearchParams } from "react-router";
import { api } from "../api";
import type { EventPage, EventSummary } from "../api-schema";
import { useAuth } from "../auth";
import { EventList } from "../components/EventList";
import { CATEGORIES, PREFECTURES } from "../events";
import { usePaged } from "../usePaged";

const FILTERS = ["q", "days", "place", "category"] as const;
type Filter = (typeof FILTERS)[number];
const ONLINE = "online";

/** 画面の条件を API の条件にする。場所の「オンライン」だけ、別の条件になる */
function apiParams(filters: URLSearchParams): URLSearchParams {
  const params = new URLSearchParams();
  for (const name of FILTERS) {
    const value = filters.get(name);
    if (!value) continue;
    if (name !== "place") params.set(name, value);
    else if (value === ONLINE) params.set("online", "true");
    else params.set("prefecture", value);
  }
  return params;
}

/** 公開イベントの一覧と検索。条件は URL に入れるので、詳細から戻っても残り、リンクで送ることもできる */
export function HomePage() {
  const { me } = useAuth();
  const [filters, setFilters] = useSearchParams();
  const query = filters.get("q") ?? "";
  const [text, setText] = useState(query);
  const params = apiParams(filters).toString();
  const filtered = params !== "";

  // me が変わると「主催」の印が変わるので、読み直す
  const { items, total, hasMore, loading, error, loadMore, reload } = usePaged<EventSummary>(
    `${me?.id ?? ""}?${params}`,
    async (cursor) => {
      const search = new URLSearchParams(params);
      if (cursor) search.set("cursor", cursor);
      const page = await api<EventPage>(`/api/events?${search}`);
      return { items: page.events, next: page.nextCursor, total: page.total };
    },
  );

  const change = (name: Filter, value: string) =>
    setFilters(
      (prev) => {
        const next = new URLSearchParams(prev);
        if (value) next.set(name, value);
        else next.delete(name);
        return next;
      },
      { replace: true },
    );

  // 戻るボタンや「条件をクリア」で URL が変わったら、入力欄も合わせる
  useEffect(() => setText((current) => (current.trim() === query ? current : query)), [query]);

  // 1文字ごとに検索しないよう、入力が止まるのを少し待つ
  useEffect(() => {
    if (text.trim() === query) return;
    const page = window.location.pathname;
    const timer = setTimeout(() => {
      // 待っている間にイベントを開いたら、探さない(探すと URL が変わり、一覧に引き戻してしまう)
      if (window.location.pathname === page) change("q", text.trim());
    }, 300);
    return () => clearTimeout(timer);
    // oxlint-disable-next-line react-hooks/exhaustive-deps -- 入力が変わったときだけ動かす
  }, [text]);

  const clear = () => {
    setText("");
    setFilters({}, { replace: true });
  };

  return (
    <>
      <h1>これからのイベント</h1>
      <form className="filters" role="search" onSubmit={(e) => e.preventDefault()}>
        <label>
          キーワード
          <input
            type="search"
            value={text}
            maxLength={100}
            placeholder="タイトル、説明、会場"
            onChange={(e) => setText(e.target.value)}
          />
        </label>
        <label>
          期間
          <select value={filters.get("days") ?? ""} onChange={(e) => change("days", e.target.value)}>
            <option value="">すべて</option>
            <option value="7">7日以内</option>
            <option value="30">30日以内</option>
          </select>
        </label>
        <label>
          場所
          <select value={filters.get("place") ?? ""} onChange={(e) => change("place", e.target.value)}>
            <option value="">すべて</option>
            <option value={ONLINE}>オンライン</option>
            {PREFECTURES.map((name) => (
              <option key={name}>{name}</option>
            ))}
          </select>
        </label>
        <label>
          カテゴリ
          <select value={filters.get("category") ?? ""} onChange={(e) => change("category", e.target.value)}>
            <option value="">すべて</option>
            {Object.entries(CATEGORIES).map(([value, name]) => (
              <option key={value} value={value}>
                {name}
              </option>
            ))}
          </select>
        </label>
      </form>
      <div className="result-line">
        <span role="status">{total === null ? "" : `${total}件のイベント`}</span>
        {filtered && (
          <button type="button" className="text-button" onClick={clear}>
            条件をクリア
          </button>
        )}
      </div>
      {error ? (
        <div className="empty">
          <p>{error}</p>
          <button type="button" className="button" onClick={reload}>
            もう一度読み込む
          </button>
        </div>
      ) : (
        <>
          <EventList events={items} />
          {total === 0 && (
            <div className="empty">
              <p>{filtered ? "条件に合うイベントはありません。" : "これからのイベントはまだありません。"}</p>
              {filtered && (
                <button type="button" className="button" onClick={clear}>
                  条件をクリアして全部見る
                </button>
              )}
            </div>
          )}
          {hasMore && (
            <div className="more">
              <button type="button" className="button" disabled={loading} onClick={loadMore}>
                もっと見る
              </button>
            </div>
          )}
        </>
      )}
    </>
  );
}
