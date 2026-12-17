import { useCallback, useEffect, useRef, useState, type FormEvent } from "react";
import { Link, useLocation } from "react-router";
import { api, errorMessage } from "../api";
import type { CommentPage, CommentResponse, EventResponse } from "../api-schema";
import { useAuth } from "../auth";
import { useFeedback } from "../feedback";
import { fullTime, relativeTime } from "../text";
import { Avatar } from "./Avatar";
import { ConfirmDialog } from "./ConfirmDialog";
import { UserMenu } from "./UserMenu";

const BODY_MAX = 500;

type Props = { event: EventResponse; inviteCode: string | undefined };

/** コメント。古いものから順に並べ、はじめは新しい30件を出す */
export function Comments({ event, inviteCode }: Props) {
  const { me } = useAuth();
  const location = useLocation();
  const { showError, showToast } = useFeedback();
  const [comments, setComments] = useState<CommentResponse[] | null>(null);
  const [cursor, setCursor] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [text, setText] = useState("");
  const [busy, setBusy] = useState(false);
  const [deleting, setDeleting] = useState<CommentResponse | null>(null);
  const path = `/api/events/${event.id}/comments`;
  const generation = useRef(0);

  const load = useCallback(
    async (before: string | null) => {
      const current = before === null ? ++generation.current : generation.current;
      const params = new URLSearchParams();
      if (inviteCode) params.set("inviteCode", inviteCode);
      if (before) params.set("cursor", before);
      setError(null);
      try {
        const page = await api<CommentPage>(`${path}?${params}`);
        if (current !== generation.current) return;
        const older = [...page.comments].reverse();
        setComments((prev) => (before === null ? older : [...older, ...(prev ?? [])]));
        setCursor(page.nextCursor);
      } catch (e) {
        if (current === generation.current) setError(errorMessage(e));
      }
    },
    [path, inviteCode],
  );
  useEffect(() => {
    void load(null);
  }, [load, me?.id]);

  const loadOlder = async () => {
    setBusy(true);
    await load(cursor);
    setBusy(false);
  };
  const submit = async (e: FormEvent) => {
    e.preventDefault();
    if (!text.trim()) return;
    setBusy(true);
    try {
      const comment = await api<CommentResponse>(path, {
        method: "POST",
        body: { body: text, ...(inviteCode ? { inviteCode } : {}) },
      });
      setComments((prev) => [...(prev ?? []), comment]);
      setText("");
      showToast("コメントしました");
    } catch (e) {
      showError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  };
  const remove = async (comment: CommentResponse) => {
    setDeleting(null);
    try {
      await api<void>(`/api/comments/${comment.id}`, { method: "DELETE" });
      setComments((prev) => (prev ?? []).filter((c) => c.id !== comment.id));
      showToast("コメントを削除しました");
    } catch (e) {
      showError(errorMessage(e));
    }
  };

  return (
    <section className="comments-section">
      <h2>コメント</h2>
      {error && (
        <p className="error">
          {error}{" "}
          <button type="button" className="text-button" onClick={() => load(null)}>
            もう一度読み込む
          </button>
        </p>
      )}
      {cursor && (
        <button type="button" className="text-button" disabled={busy} onClick={loadOlder}>
          前のコメントを見る
        </button>
      )}
      {comments?.length === 0 && <p className="muted">まだコメントはありません。気になることを主催者に聞けます。</p>}
      {comments && comments.length > 0 && (
        <ul className="comments" aria-label="コメント">
          {comments.map((c) => (
            <li key={c.id}>
              <Avatar user={c.user} />
              <div>
                <div className="comment-head">
                  <b>{c.user.displayName}</b>
                  {c.byHost && <span className="by-host">主催者</span>}
                  <span className="muted" title={fullTime(c.createdAt)}>
                    {relativeTime(c.createdAt)}
                  </span>
                  {c.mine && (
                    <button type="button" className="text-button" onClick={() => setDeleting(c)}>
                      削除
                    </button>
                  )}
                  <UserMenu
                    user={c.user}
                    report={{ eventId: event.id, commentId: c.id, inviteCode }}
                    onRestricted={() => load(null)}
                  />
                </div>
                <p>{c.body}</p>
              </div>
            </li>
          ))}
        </ul>
      )}
      {me ? (
        <form className="comment-form" onSubmit={submit}>
          <label htmlFor="comment">コメントを書く</label>
          <textarea id="comment" rows={3} maxLength={BODY_MAX} value={text} onChange={(e) => setText(e.target.value)} />
          <div className="form-foot">
            <span className="small muted">あと{BODY_MAX - text.length}字</span>
            <button type="submit" className="button primary" disabled={busy || !text.trim()}>
              コメントする
            </button>
          </div>
        </form>
      ) : (
        <p>
          <Link to={`/login?next=${encodeURIComponent(location.pathname)}`}>ログイン</Link>するとコメントできます。
        </p>
      )}
      {deleting && (
        <ConfirmDialog
          title="コメントを削除しますか？"
          message="元には戻せません。"
          confirmLabel="削除する"
          onConfirm={() => remove(deleting)}
          onCancel={() => setDeleting(null)}
        />
      )}
    </section>
  );
}
