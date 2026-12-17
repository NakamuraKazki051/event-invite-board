import type { ReactNode } from "react";
import type { EventPage, EventSummary } from "../api-schema";
import { api } from "../api";
import { usePaged } from "../usePaged";
import { EventList } from "./EventList";

/** イベントの一覧を読む。viewer は見ている人の ID(変わると「主催」「参加予定」の印も変わるので、読み直す) */
export function usePagedEvents(path: string, params: string, viewer: string | undefined) {
  return usePaged<EventSummary>(`${viewer ?? ""} ${path}?${params}`, async (cursor) => {
    const search = new URLSearchParams(params);
    if (cursor) search.set("cursor", cursor);
    const page = await api<EventPage>(`${path}?${search}`);
    return { items: page.events, next: page.nextCursor, total: page.total };
  });
}

type Props = {
  list: ReturnType<typeof usePagedEvents>;
  /** 1件も無いときの表示 */
  empty: ReactNode;
};

/** イベントの一覧と、「もっと見る」・読めなかったとき・1件も無いときの表示 */
export function PagedEvents({ list, empty }: Props) {
  const { items, total, hasMore, loading, error, loadMore, reload } = list;
  if (error) {
    return (
      <div className="empty">
        <p>{error}</p>
        <button type="button" className="button" onClick={reload}>
          もう一度読み込む
        </button>
      </div>
    );
  }
  return (
    <>
      <EventList events={items} />
      {total === 0 && <div className="empty">{empty}</div>}
      {hasMore && (
        <div className="more">
          <button type="button" className="button" disabled={loading} onClick={loadMore}>
            もっと見る
          </button>
        </div>
      )}
    </>
  );
}
