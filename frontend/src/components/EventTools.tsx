import { useState } from "react";
import { api, errorMessage } from "../api";
import type { EventResponse } from "../api-schema";
import { useAuth } from "../auth";
import { isOver } from "../events";
import { useFeedback } from "../feedback";

type Props = { event: EventResponse; inviteCode: string | undefined; onChange: (event: EventResponse) => void };

/** 「気になる」と、カレンダーアプリ用のファイル */
export function EventTools({ event, inviteCode, onChange }: Props) {
  const { me } = useAuth();
  const { showError, showToast } = useFeedback();
  const [busy, setBusy] = useState(false);
  const open = !event.cancelled && !event.hidden && !isOver(event);
  // 終わったイベントからも外せるよう、付けてあるときは出し続ける
  const canBookmark = me !== null && !event.hosting && !event.inviteOnly && (open || event.bookmarked);

  const toggle = async () => {
    setBusy(true);
    try {
      await api<void>(`/api/events/${event.id}/bookmark`, { method: event.bookmarked ? "DELETE" : "PUT" });
      onChange({ ...event, bookmarked: !event.bookmarked });
      showToast(event.bookmarked ? "「気になる」から外しました" : "「気になる」に入れました");
    } catch (e) {
      showError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  };
  const download = async () => {
    try {
      // ファイルはブラウザが直接取りに行くので、先にログインの期限を延ばしておく
      if (me) await api("/api/auth/me");
      const query = inviteCode ? `?inviteCode=${encodeURIComponent(inviteCode)}` : "";
      window.location.assign(`/api/events/${event.id}/calendar.ics${query}`);
    } catch (e) {
      showError(errorMessage(e));
    }
  };

  return (
    <>
      {canBookmark && (
        <button type="button" className="button" aria-pressed={event.bookmarked} disabled={busy} onClick={toggle}>
          {event.bookmarked ? "★ 気になるに入れています" : "☆ 気になる"}
        </button>
      )}
      {open && (
        <button type="button" className="button" onClick={download}>
          カレンダーに追加
        </button>
      )}
    </>
  );
}
