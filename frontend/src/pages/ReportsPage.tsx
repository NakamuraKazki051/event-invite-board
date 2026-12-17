import { useState } from "react";
import { Link } from "react-router";
import { api, errorMessage } from "../api";
import type { ReportPage, ReportResponse } from "../api-schema";
import { useMe } from "../auth";
import { useFeedback } from "../feedback";
import { REASONS } from "../reports";
import { fullTime } from "../text";
import { unreadChanged } from "../unread";
import { usePaged } from "../usePaged";

/** 通報の一覧。管理者だけが使う(管理者でなければ API が 404 を返す) */
export function ReportsPage() {
  const { showError, showToast } = useFeedback();
  const [handled, setHandled] = useState(false);
  const [busy, setBusy] = useState(false);
  const { items, hasMore, loading, error, loadMore, reload } = usePaged<ReportResponse>(
    `${useMe().id} ${handled}`,
    async (cursor) => {
      const page = await api<ReportPage>(`/api/admin/reports?handled=${handled}${cursor ? `&cursor=${cursor}` : ""}`);
      return { items: page.reports, next: page.nextCursor, total: page.reports.length };
    },
  );

  const act = async (path: string, method: "PUT" | "DELETE" | "POST", done: string) => {
    setBusy(true);
    try {
      await api<void>(`/api/admin/${path}`, { method });
      showToast(done);
      unreadChanged();
      reload();
    } catch (e) {
      showError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  };
  const target = (r: ReportResponse) => (r.commentId ? `comments/${r.commentId}/hidden` : `events/${r.eventId}/hidden`);

  return (
    <div className="narrow">
      <h1>通報</h1>
      <label className="past-toggle">
        <input type="checkbox" checked={handled} onChange={(e) => setHandled(e.target.checked)} />
        対応済みを見る
      </label>
      {error && <p className="error">{error}</p>}
      {!error && !loading && items.length === 0 && (
        <div className="empty">
          <p>{handled ? "対応済みの通報はありません。" : "対応が必要な通報はありません。"}</p>
        </div>
      )}
      <ul className="reports stack" aria-label="通報">
        {items.map((r) => (
          <li className="sheet" key={r.id}>
            <p>
              <b>{REASONS[r.reason]}</b> <span className="small muted">{fullTime(r.createdAt)}</span>
            </p>
            {r.detail && <p>{r.detail}</p>}
            <p className="small muted">通報した人：{r.reporter.displayName}</p>
            <blockquote>
              <p className="small">
                {r.commentId ? "コメント" : "イベント"}：{r.author.displayName}
              </p>
              <p className="reported">{r.body}</p>
              <Link to={`/events/${r.eventId}`}>{r.eventTitle}</Link>
            </blockquote>
            <div className="report-actions">
              {r.hidden ? (
                <button type="button" className="button" disabled={busy} onClick={() => act(target(r), "DELETE", "もう一度表示しました")}>
                  非表示をやめる
                </button>
              ) : (
                <button type="button" className="button danger" disabled={busy} onClick={() => act(target(r), "PUT", "非表示にしました")}>
                  非表示にする
                </button>
              )}
              {!r.handled && (
                <button type="button" className="button" disabled={busy} onClick={() => act(`reports/${r.id}/handled`, "POST", "対応済みにしました")}>
                  問題なしにする
                </button>
              )}
            </div>
          </li>
        ))}
      </ul>
      {hasMore && (
        <button type="button" className="button" disabled={loading} onClick={loadMore}>
          もっと見る
        </button>
      )}
    </div>
  );
}
