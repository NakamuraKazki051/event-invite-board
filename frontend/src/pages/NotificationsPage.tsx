import { useEffect } from "react";
import { Link } from "react-router";
import { api } from "../api";
import type { NotificationPage, NotificationResponse } from "../api-schema";
import { useMe } from "../auth";
import { fullTime, relativeTime } from "../text";
import { unreadChanged } from "../unread";
import { usePaged } from "../usePaged";

const MESSAGES: Record<NotificationResponse["kind"], (n: NotificationResponse) => string> = {
  PROMOTED: () => "席が空いたので、キャンセル待ちから参加になりました",
  EVENT_HIDDEN: () => "運営が、あなたのイベントを非表示にしました",
  EVENT_CHANGED: () => "申し込んだイベントの日時か場所が変わりました",
  EVENT_CANCELLED: () => "申し込んだイベントが中止になりました",
  JOINED: (n) => `${n.actorName}さんが参加を申し込みました`,
  COMMENTED: (n) => `${n.actorName}さんがコメントしました`,
};

/** 自分への通知。開いたら、出した分を読んだことにする(今回はじめて見たものの印は、画面を離れるまで残す) */
export function NotificationsPage() {
  const { items, hasMore, loading, error, loadMore, reload } = usePaged<NotificationResponse>(useMe().id, async (cursor) => {
    const page = await api<NotificationPage>(`/api/me/notifications${cursor ? `?cursor=${cursor}` : ""}`);
    return { items: page.notifications, next: page.nextCursor, total: page.notifications.length };
  });

  // 一番新しいものまで読んだことにするので、続きを読んでも送り直さない
  const newest = items[0];
  useEffect(() => {
    if (!newest || newest.read) return;
    api<void>("/api/me/notifications/read", { method: "POST", body: { upTo: Number(newest.id) } })
      .then(unreadChanged)
      .catch(() => {});
  }, [newest]);

  return (
    <div className="narrow">
      <h1>通知</h1>
      {error && (
        <div className="empty">
          <p>{error}</p>
          <button type="button" className="button" onClick={reload}>
            もう一度読み込む
          </button>
        </div>
      )}
      {!error && !loading && items.length === 0 && (
        <div className="empty">
          <p>通知はありません。参加するイベントの変更や、主催するイベントへの参加とコメントを、ここでお知らせします。</p>
        </div>
      )}
      {items.length > 0 && (
        <ul className="notifications" aria-label="通知">
          {items.map((n) => (
            <li key={n.id} className={n.read ? undefined : "unread"}>
              <Link to={`/events/${n.eventId}`}>
                <span>
                  {!n.read && <span className="badge">新着</span>} {MESSAGES[n.kind](n)}
                </span>
                <b>{n.eventTitle}</b>
                <span className="small muted" title={fullTime(n.createdAt)}>
                  {relativeTime(n.createdAt)}
                </span>
              </Link>
            </li>
          ))}
        </ul>
      )}
      {hasMore && (
        <button type="button" className="button" disabled={loading} onClick={loadMore}>
          もっと見る
        </button>
      )}
    </div>
  );
}
