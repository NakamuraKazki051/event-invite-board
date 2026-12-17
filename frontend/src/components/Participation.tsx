import { useEffect, useState } from "react";
import { Link, useLocation } from "react-router";
import { api, ApiError, errorMessage } from "../api";
import type { EventResponse, PublicUser } from "../api-schema";
import { useAuth } from "../auth";
import { isFull } from "../events";
import { useFeedback } from "../feedback";
import { Avatar } from "./Avatar";
import { ConfirmDialog } from "./ConfirmDialog";

type Props = {
  event: EventResponse;
  /** 招待リンクから開いたときのコード */
  inviteCode: string | undefined;
  onChange: (event: EventResponse) => void;
  reload: () => void;
};

/** 参加する・取り消すボタン。主催者以外に出す */
export function Participation({ event, inviteCode, onChange, reload }: Props) {
  const { me } = useAuth();
  const location = useLocation();
  const { showError, clearError, showToast } = useFeedback();
  const [busy, setBusy] = useState(false);
  const [confirming, setConfirming] = useState(false);
  const path = `/api/events/${event.id}/participation`;

  const join = async () => {
    setBusy(true);
    clearError();
    try {
      onChange(await api<EventResponse>(path, { method: "POST", body: inviteCode ? { inviteCode } : {} }));
      showToast("参加を申し込みました");
    } catch (e) {
      showError(errorMessage(e));
      // 見ている間に満席や中止になった。今の様子に直す
      if (e instanceof ApiError && e.status === 409) reload();
    } finally {
      setBusy(false);
    }
  };
  const leave = async () => {
    setConfirming(false);
    setBusy(true);
    clearError();
    try {
      await api<void>(path, { method: "DELETE" });
      showToast("参加を取り消しました");
    } catch (e) {
      showError(errorMessage(e));
    } finally {
      setBusy(false);
      reload();
    }
  };

  if (event.joined) {
    return (
      <div className="action">
        <p className="notice-line">参加予定です</p>
        <button type="button" className="button wide" disabled={busy} onClick={() => setConfirming(true)}>
          参加を取り消す
        </button>
        {confirming && (
          <ConfirmDialog
            title="参加を取り消しますか？"
            message={
              event.inviteOnly
                ? "もう一度見たり参加したりするには、招待リンクが必要になります。"
                : "満席になると、もう一度参加できないことがあります。"
            }
            confirmLabel="取り消す"
            onConfirm={leave}
            onCancel={() => setConfirming(false)}
          />
        )}
      </div>
    );
  }
  if (isFull(event)) {
    return (
      <div className="action">
        <button type="button" className="button wide" disabled>
          満席です
        </button>
        <p className="small muted">取り消しが出ると、また参加できるようになります。</p>
      </div>
    );
  }
  return (
    <div className="action">
      {me ? (
        <button type="button" className="button primary wide" disabled={busy} onClick={join}>
          参加する
        </button>
      ) : (
        <Link className="button primary wide" to={`/login?next=${encodeURIComponent(location.pathname)}`}>
          ログインして参加する
        </Link>
      )}
    </div>
  );
}

/** 参加者の一覧。主催者だけに出す */
export function Participants({ event }: { event: EventResponse }) {
  const [people, setPeople] = useState<PublicUser[]>([]);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let stale = false;
    setError(null);
    api<PublicUser[]>(`/api/events/${event.id}/participants`)
      .then((found) => !stale && setPeople(found))
      .catch((e) => !stale && setError(errorMessage(e)));
    return () => {
      stale = true;
    };
  }, [event.id, event.participantCount]);

  const rest = event.participantCount - people.length;
  return (
    <section className="participants">
      <h2>参加者 {event.participantCount}人</h2>
      {error ? (
        <p className="error">{error}</p>
      ) : event.participantCount === 0 ? (
        <p className="muted">まだ参加者はいません。</p>
      ) : (
        <ul className="people" aria-label="参加者">
          {people.map((user) => (
            <li key={user.id}>
              <Avatar user={user} />
              {user.displayName}
            </li>
          ))}
          {people.length > 0 && rest > 0 && <li className="muted">ほか{rest}人</li>}
        </ul>
      )}
    </section>
  );
}
