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

/** 参加する・取り消す・キャンセル待ちのボタン。主催者以外に出す */
export function Participation({ event, inviteCode, onChange, reload }: Props) {
  const { me } = useAuth();
  const location = useLocation();
  const { showError, clearError, showToast } = useFeedback();
  const [busy, setBusy] = useState(false);
  const [confirming, setConfirming] = useState(false);
  const path = `/api/events/${event.id}/participation`;
  const waitlistPath = `/api/events/${event.id}/waitlist`;

  const apply = async (to: string, done: string) => {
    setBusy(true);
    clearError();
    try {
      const changed = await api<EventResponse>(to, { method: "POST", body: inviteCode ? { inviteCode } : {} });
      onChange(changed);
      showToast(changed.joined ? "参加を申し込みました" : done);
    } catch (e) {
      showError(errorMessage(e));
      // 見ている間に、満席や中止になったか席が空いた。今の様子に直す
      if (e instanceof ApiError && e.status === 409) reload();
    } finally {
      setBusy(false);
    }
  };
  const quit = async (from: string, done: string) => {
    setConfirming(false);
    setBusy(true);
    clearError();
    try {
      await api<void>(from, { method: "DELETE" });
      showToast(done);
    } catch (e) {
      showError(errorMessage(e));
    } finally {
      setBusy(false);
      reload();
    }
  };
  const join = () => apply(path, "参加を申し込みました");
  const leave = () => quit(path, "参加を取り消しました");
  const wait = () => apply(waitlistPath, "キャンセル待ちに入りました");
  const stopWaiting = () => quit(waitlistPath, "キャンセル待ちをやめました");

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
  if (event.waitlistPosition !== null) {
    return (
      <div className="action">
        <p className="notice-line">キャンセル待ち中です（{event.waitlistPosition}番目）</p>
        <p className="small muted">席が空くと自動で参加になり、通知が届きます。</p>
        <button type="button" className="button wide" disabled={busy} onClick={stopWaiting}>
          キャンセル待ちをやめる
        </button>
      </div>
    );
  }
  if (isFull(event)) {
    return (
      <div className="action">
        <p className="notice-line">満席です</p>
        {me ? (
          <button type="button" className="button primary wide" disabled={busy} onClick={wait}>
            キャンセル待ちをする
          </button>
        ) : (
          <Link className="button primary wide" to={`/login?next=${encodeURIComponent(location.pathname)}`}>
            ログインしてキャンセル待ちをする
          </Link>
        )}
        <p className="small muted">席が空くと、申し込んだ順に自動で参加になります。</p>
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
