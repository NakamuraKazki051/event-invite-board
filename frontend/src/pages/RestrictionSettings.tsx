import { useEffect, useState } from "react";
import { api, errorMessage } from "../api";
import type { PublicUser, Restrictions } from "../api-schema";
import { Avatar } from "../components/Avatar";
import { useFeedback } from "../feedback";

/** 設定画面の「ブロックとミュート」。している人を見て、解除する */
export function RestrictionSettings() {
  const { showError, showToast } = useFeedback();
  const [lists, setLists] = useState<Restrictions | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    let stale = false;
    api<Restrictions>("/api/me/restrictions")
      .then((found) => !stale && setLists(found))
      .catch((e) => !stale && setError(errorMessage(e)));
    return () => {
      stale = true;
    };
  }, []);

  const remove = async (kind: "BLOCK" | "MUTE", user: PublicUser) => {
    setBusy(true);
    try {
      await api<void>(`/api/me/restrictions/${kind}/${encodeURIComponent(user.id)}`, { method: "DELETE" });
      const key = kind === "BLOCK" ? "blocked" : "muted";
      setLists((prev) => prev && { ...prev, [key]: prev[key].filter((u) => u.id !== user.id) });
      showToast(`${user.displayName}さんの${kind === "BLOCK" ? "ブロック" : "ミュート"}を解除しました`);
    } catch (e) {
      showError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  };

  const list = (kind: "BLOCK" | "MUTE", name: string, users: PublicUser[]) => (
    <div>
      <h3>{name}している人</h3>
      {users.length === 0 ? (
        <p className="muted">いません。</p>
      ) : (
        <ul className="session-list" aria-label={`${name}している人`}>
          {users.map((user) => (
            <li key={user.id}>
              <div className="person">
                <Avatar user={user} />
                <strong>{user.displayName}</strong>
              </div>
              <button
                type="button"
                className="button"
                disabled={busy}
                aria-label={`${user.displayName}さんの${name}を解除`}
                onClick={() => remove(kind, user)}
              >
                解除
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  );

  return (
    <section className="sheet form">
      <h2>ブロックとミュート</h2>
      <p className="muted">
        ブロックした人は、あなたのイベントに参加もコメントもできません。ブロックかミュートした人のイベントとコメントは、あなたの画面に出ません。どちらも、主催者名やコメントの「…」から付けられます。
      </p>
      {error ? (
        <p className="error">{error}</p>
      ) : lists === null ? (
        <p className="muted">読み込み中…</p>
      ) : (
        <>
          {list("BLOCK", "ブロック", lists.blocked)}
          {list("MUTE", "ミュート", lists.muted)}
        </>
      )}
    </section>
  );
}
