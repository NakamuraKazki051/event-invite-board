import { useState } from "react";
import { Link, useNavigate, useParams } from "react-router";
import { api, errorMessage } from "../api";
import type { EventResponse } from "../api-schema";
import { useAuth } from "../auth";
import { Avatar } from "../components/Avatar";
import { Comments } from "../components/Comments";
import { ConfirmDialog } from "../components/ConfirmDialog";
import { EventStatus } from "../components/EventStatus";
import { Participants, Participation } from "../components/Participation";
import { EventTools } from "../components/EventTools";
import { UserMenu } from "../components/UserMenu";
import { CATEGORIES, isOver, japanDate, placeText, timeRange } from "../events";
import { useFeedback } from "../feedback";
import { useEvent } from "../useEvent";

/** イベントの詳細。/events/番号 と、招待リンクの /invite/コード の両方で使う */
export function EventPage() {
  const { id, code } = useParams();
  const { me, loading } = useAuth();
  const path = code === undefined ? `/api/events/${id}` : `/api/invites/${encodeURIComponent(code)}`;
  // ログイン中か分かる前に読むと、主催者向けの内容が無いまま一度出てしまうので待つ
  if (loading) return <p className="empty">読み込み中…</p>;
  return <EventDetail key={path} path={path} inviteCode={code} viewer={me?.id} />;
}

type DetailProps = { path: string; inviteCode: string | undefined; viewer: string | undefined };

function EventDetail({ path, inviteCode, viewer }: DetailProps) {
  const { event, setEvent, ...status } = useEvent(path, viewer);
  if (!event) return <EventStatus {...status} />;

  const { shortDay, weekday } = japanDate(event.startsAt);
  return (
    <div className="detail">
      <header className={event.inviteOnly ? "sheet head invited" : "sheet head"}>
        {event.inviteOnly && (
          <p className="invite-from">
            {event.hosting ? "招待した人だけに公開しています" : `${event.host.displayName}さんからの招待です`}
          </p>
        )}
        {event.hidden && <p className="notice-line cancelled">運営が非表示にしています。ほかの人には見えません。</p>}
        {event.cancelled && <p className="notice-line cancelled">このイベントは中止になりました。</p>}
        {event.imageUrl && <img className="cover" src={event.imageUrl} alt="" />}
        <h1>{event.title}</h1>
        <div className="host">
          <Avatar user={event.host} />
          <span>主催：{event.host.displayName}</span>
          <span className="muted">{CATEGORIES[event.category]}</span>
          <UserMenu user={event.host} report={{ eventId: event.id, inviteCode }} onRestricted={status.retry} />
        </div>
      </header>
      <article className="sheet body">
        <p className="description">{event.description}</p>
        {event.hosting && <Participants event={event} />}
        <Comments event={event} inviteCode={inviteCode} />
      </article>
      <aside className="side" aria-label="日時と場所">
        <div className="ticket">
          <div className="ticket-date">
            <b>{shortDay}</b>
            <span>{weekday}曜日</span>
          </div>
          <dl>
            <dt>時間</dt>
            <dd>{timeRange(event)}</dd>
            <dt>場所</dt>
            <dd>{placeText(event)}</dd>
            {event.online && (
              <>
                <dt>参加URL</dt>
                <dd>
                  {event.onlineUrl ? (
                    <a href={event.onlineUrl} target="_blank" rel="noopener noreferrer">
                      {event.onlineUrl}
                    </a>
                  ) : (
                    <span className="muted">参加すると表示されます</span>
                  )}
                </dd>
              </>
            )}
            <dt>参加</dt>
            <dd>
              {event.capacity === null
                ? `${event.participantCount}人（定員なし）`
                : `${event.participantCount} / ${event.capacity}人`}
              {event.waitlistCount > 0 && `（キャンセル待ち ${event.waitlistCount}人）`}
            </dd>
          </dl>
          <EventActions event={event} inviteCode={inviteCode} onChange={setEvent} reload={status.retry} />
          {event.hosting && !event.hidden && <DeleteEvent event={event} />}
        </div>
        <EventTools event={event} inviteCode={inviteCode} onChange={setEvent} />
        {event.inviteOnly ? (
          event.inviteCode && <InviteLink event={event} code={event.inviteCode} onChange={setEvent} />
        ) : (
          <CopyButton link={`${location.origin}/events/${event.id}`}>イベントのリンクをコピー</CopyButton>
        )}
      </aside>
    </div>
  );
}

type ChangeProps = { event: EventResponse; onChange: (event: EventResponse) => void };

type ActionProps = ChangeProps & { inviteCode: string | undefined; reload: () => void };

/** 主催者には編集と中止、ほかの人には参加のボタンを出す */
function EventActions({ event, inviteCode, onChange, reload }: ActionProps) {
  const { showError, showToast } = useFeedback();
  const [confirming, setConfirming] = useState(false);

  if (event.cancelled || event.hidden || isOver(event)) {
    return (
      <div className="action">
        <button type="button" className="button wide" disabled>
          {event.cancelled ? "このイベントは中止です" : event.hidden ? "非表示になっています" : "終了しました"}
        </button>
      </div>
    );
  }
  if (!event.hosting) {
    return <Participation event={event} inviteCode={inviteCode} onChange={onChange} reload={reload} />;
  }

  const cancel = async () => {
    setConfirming(false);
    try {
      onChange(await api<EventResponse>(`/api/events/${event.id}/cancel`, { method: "POST" }));
      showToast("イベントを中止しました");
    } catch (e) {
      showError(errorMessage(e));
    }
  };

  return (
    <div className="action">
      <Link className="button wide" to={`/events/${event.id}/edit`}>
        編集する
      </Link>
      <button type="button" className="button danger wide" onClick={() => setConfirming(true)}>
        イベントを中止する
      </button>
      {confirming && (
        <ConfirmDialog
          title="イベントを中止しますか？"
          message="イベントのページには「中止」と表示され、参加する人とキャンセル待ちの人に通知が届きます。元には戻せません。"
          confirmLabel="中止する"
          onConfirm={cancel}
          onCancel={() => setConfirming(false)}
        />
      )}
    </div>
  );
}

/** 参加する人もキャンセル待ちの人もいなければ、主催者は削除できる(いれば、知らせるために中止を使う) */
function DeleteEvent({ event }: { event: EventResponse }) {
  const { showError, showToast } = useFeedback();
  const navigate = useNavigate();
  const [confirming, setConfirming] = useState(false);

  if (event.participantCount > 0 || event.waitlistCount > 0) return null;

  const remove = async () => {
    setConfirming(false);
    try {
      await api(`/api/events/${event.id}`, { method: "DELETE" });
      showToast("イベントを削除しました");
      navigate("/me/events/hosting");
    } catch (e) {
      showError(errorMessage(e));
    }
  };

  return (
    <div className="action">
      <button type="button" className="text-button" onClick={() => setConfirming(true)}>
        イベントを削除する
      </button>
      {confirming && (
        <ConfirmDialog
          title="イベントを削除しますか？"
          message="イベントのページ、画像、コメントがすべて消えます。元には戻せません。"
          confirmLabel="削除する"
          onConfirm={remove}
          onCancel={() => setConfirming(false)}
        />
      )}
    </div>
  );
}

function InviteLink({ event, code, onChange }: ChangeProps & { code: string }) {
  const { showError, showToast } = useFeedback();
  const [confirming, setConfirming] = useState(false);
  const link = `${location.origin}/invite/${code}`;

  const renew = async () => {
    setConfirming(false);
    try {
      onChange(await api<EventResponse>(`/api/events/${event.id}/invite-code`, { method: "POST" }));
      showToast("新しいリンクにしました");
    } catch (e) {
      showError(errorMessage(e));
    }
  };

  return (
    <div className="invite-box">
      <h2>招待リンク</h2>
      <p className="small">このリンクを知っている人は、誰でもイベントを見られます。</p>
      <div className="link-row">
        <input readOnly aria-label="招待リンク" value={link} onFocus={(e) => e.target.select()} />
        <CopyButton link={link}>コピー</CopyButton>
      </div>
      {!event.cancelled && !isOver(event) && (
        <button type="button" className="text-button" onClick={() => setConfirming(true)}>
          リンクを作り直す
        </button>
      )}
      {confirming && (
        <ConfirmDialog
          title="招待リンクを作り直しますか？"
          message="今のリンクは使えなくなります。招待した人に、新しいリンクを送り直してください。"
          confirmLabel="作り直す"
          onConfirm={renew}
          onCancel={() => setConfirming(false)}
        />
      )}
    </div>
  );
}

function CopyButton({ link, children }: { link: string; children: string }) {
  const { showError, showToast } = useFeedback();
  const copy = async () => {
    try {
      await navigator.clipboard.writeText(link);
      showToast("リンクをコピーしました");
    } catch {
      showError(`コピーできませんでした。次のリンクを選んでコピーしてください: ${link}`);
    }
  };
  return (
    <button type="button" className="button" onClick={copy}>
      {children}
    </button>
  );
}
