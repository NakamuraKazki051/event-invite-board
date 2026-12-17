import { useCallback, useEffect, useRef, useState } from "react";
import { api, errorMessage } from "../api";
import type { PublicUser } from "../api-schema";
import { useAuth } from "../auth";
import { useFeedback } from "../feedback";
import { ConfirmDialog } from "./ConfirmDialog";
import { ReportDialog, type ReportTarget } from "./ReportDialog";

type Props = {
  user: PublicUser;
  /** この人が書いたもの。通報するときに使う */
  report: ReportTarget;
  /** ブロック・ミュートしたあと。表示中のものを読み直す */
  onRestricted: () => void;
};

/** ほかの人に付ける「…」メニュー。ミュート、ブロック、通報。自分と、ログインしていない人には出さない */
export function UserMenu({ user, report, onRestricted }: Props) {
  const { me } = useAuth();
  const { showError, showToast } = useFeedback();
  const [open, setOpen] = useState(false);
  const [confirming, setConfirming] = useState(false);
  const [reporting, setReporting] = useState(false);
  const rootRef = useRef<HTMLDivElement>(null);

  // 外を押すか Esc で閉じる
  useEffect(() => {
    if (!open) return;
    const onPointer = (e: PointerEvent) => !rootRef.current?.contains(e.target as Node) && setOpen(false);
    const onKey = (e: KeyboardEvent) => e.key === "Escape" && setOpen(false);
    document.addEventListener("pointerdown", onPointer);
    document.addEventListener("keydown", onKey);
    return () => {
      document.removeEventListener("pointerdown", onPointer);
      document.removeEventListener("keydown", onKey);
    };
  }, [open]);

  const closeReport = useCallback(() => setReporting(false), []);
  if (!me || me.id === user.id) return null;

  const restrict = async (kind: "BLOCK" | "MUTE") => {
    setOpen(false);
    setConfirming(false);
    try {
      await api<void>(`/api/me/restrictions/${kind}/${encodeURIComponent(user.id)}`, { method: "PUT" });
      showToast(`${user.displayName}さんを${kind === "BLOCK" ? "ブロック" : "ミュート"}しました`);
      onRestricted();
    } catch (e) {
      showError(errorMessage(e));
    }
  };

  return (
    <div className="user-menu" ref={rootRef}>
      <button
        type="button"
        className="user-menu-button"
        aria-label={`${user.displayName}さんへの操作`}
        aria-expanded={open}
        onClick={() => setOpen(!open)}
      >
        …
      </button>
      {open && (
        <div className="user-menu-items">
          <button type="button" onClick={() => restrict("MUTE")}>
            ミュートする
          </button>
          <button
            type="button"
            onClick={() => {
              setOpen(false);
              setConfirming(true);
            }}
          >
            ブロックする
          </button>
          <button
            type="button"
            onClick={() => {
              setOpen(false);
              setReporting(true);
            }}
          >
            通報する
          </button>
        </div>
      )}
      {reporting && <ReportDialog target={report} onClose={closeReport} />}
      {confirming && (
        <ConfirmDialog
          title={`${user.displayName}さんをブロックしますか？`}
          message="あなたのイベントに参加もコメントもできなくなり、これからのイベントの参加者からも外れます。相手には知らせません。"
          confirmLabel="ブロックする"
          onConfirm={() => restrict("BLOCK")}
          onCancel={() => setConfirming(false)}
        />
      )}
    </div>
  );
}
