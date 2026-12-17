import { useEffect, useRef, useState, type FormEvent } from "react";
import { api, errorMessage } from "../api";
import type { ReportRequest } from "../api-schema";
import { useFeedback } from "../feedback";
import { REASONS } from "../reports";

const DETAIL_MAX = 500;

/** commentId が無ければ、イベントへの通報 */
export type ReportTarget = { eventId: string; commentId?: string; inviteCode?: string };

type Props = { target: ReportTarget; onClose: () => void };

/** 通報の理由を選んで送る。Esc か「キャンセル」で閉じる(書いた文が消えないよう、背景を押しても閉じない) */
export function ReportDialog({ target, onClose }: Props) {
  const { showError, showToast } = useFeedback();
  const [reason, setReason] = useState<ReportRequest["reason"] | "">("");
  const [detail, setDetail] = useState("");
  const [busy, setBusy] = useState(false);
  const firstRef = useRef<HTMLSelectElement>(null);

  useEffect(() => {
    firstRef.current?.focus();
    const onKey = (e: KeyboardEvent) => e.key === "Escape" && onClose();
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [onClose]);

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    if (!reason) return;
    setBusy(true);
    try {
      await api<void>("/api/reports", {
        method: "POST",
        body: {
          eventId: Number(target.eventId),
          reason,
          detail,
          ...(target.commentId ? { commentId: Number(target.commentId) } : {}),
          ...(target.inviteCode ? { inviteCode: target.inviteCode } : {}),
        },
      });
      showToast("通報しました。運営が確認します");
      onClose();
    } catch (error) {
      showError(errorMessage(error));
      setBusy(false);
    }
  };

  return (
    <div className="modal-backdrop">
      <form className="modal form" role="dialog" aria-modal="true" aria-labelledby="report-title" onSubmit={submit}>
        <h2 id="report-title">{target.commentId ? "コメントを通報する" : "イベントを通報する"}</h2>
        <label>
          理由
          <select ref={firstRef} value={reason} onChange={(e) => setReason(e.target.value as ReportRequest["reason"])}>
            <option value="" disabled>
              選んでください
            </option>
            {Object.entries(REASONS).map(([value, name]) => (
              <option key={value} value={value}>
                {name}
              </option>
            ))}
          </select>
        </label>
        <label>
          くわしい内容（なくてもかまいません）
          <textarea rows={3} maxLength={DETAIL_MAX} value={detail} onChange={(e) => setDetail(e.target.value)} />
        </label>
        <p className="small muted">相手には知らせません。</p>
        <div className="modal-actions">
          <button type="button" className="button" onClick={onClose}>
            キャンセル
          </button>
          <button type="submit" className="button primary" disabled={!reason || busy}>
            通報する
          </button>
        </div>
      </form>
    </div>
  );
}
