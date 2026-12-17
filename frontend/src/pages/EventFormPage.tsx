import { useEffect, useRef, useState, type ChangeEvent, type FormEvent, type ReactNode } from "react";
import { Link, useNavigate, useParams } from "react-router";
import { api, errorMessage } from "../api";
import type { EventRequest, EventResponse } from "../api-schema";
import { useMe } from "../auth";
import { EventStatus } from "../components/EventStatus";
import { CATEGORIES, fromInput, isOver, japanDate, PREFECTURES, toInput, type Category } from "../events";
import { useFeedback } from "../feedback";
import { prepareImage } from "../image";
import { useEvent } from "../useEvent";

const TITLE_MAX = 100;
const DESCRIPTION_MAX = 2000;
const CAPACITY_MAX = 1000;

type Values = {
  inviteOnly: boolean;
  title: string;
  category: Category;
  start: string;
  end: string;
  online: boolean;
  prefecture: string;
  place: string;
  onlineUrl: string;
  capacity: string;
  unlimited: boolean;
  description: string;
};
type TextField = "title" | "start" | "end" | "prefecture" | "place" | "onlineUrl" | "capacity" | "description";
type Errors = Partial<Record<TextField, string>>;

/** 新しいイベントは、1週間後の13時〜15時から始める */
function newValues(): Values {
  const { day } = japanDate(new Date(Date.now() + 7 * 86400_000).toISOString());
  return {
    inviteOnly: false, title: "", category: "STUDY", start: `${day}T13:00`, end: `${day}T15:00`, online: false,
    prefecture: "東京都", place: "", onlineUrl: "", capacity: "10", unlimited: false, description: "",
  };
}

function valuesOf(event: EventResponse): Values {
  return {
    inviteOnly: event.inviteOnly, title: event.title, category: event.category,
    start: toInput(event.startsAt), end: toInput(event.endsAt), online: event.online,
    prefecture: event.prefecture ?? "東京都", place: event.place ?? "", onlineUrl: event.onlineUrl ?? "",
    capacity: event.capacity?.toString() ?? "", unlimited: event.capacity === null, description: event.description,
  };
}

/** 送る前の確かめ。サーバーも同じことを確かめる */
function check(v: Values, event: EventResponse | null): Errors {
  const errors: Errors = {};
  if (!v.title.trim()) errors.title = "タイトルを入力してください";
  const startChanged = !event || toInput(event.startsAt) !== v.start;
  if (!v.start) errors.start = "開始日時を入力してください";
  else if (startChanged && Date.parse(fromInput(v.start)) <= Date.now()) errors.start = "これからの日時にしてください";
  if (!v.end) errors.end = "終了日時を入力してください";
  else if (v.end <= v.start) errors.end = "終了は開始より後にしてください";
  else if (Date.parse(fromInput(v.end)) <= Date.now()) errors.end = "これからの日時にしてください";
  if (!v.online && !v.place.trim()) errors.place = "住所か会場名を入力してください";
  if (v.online && !/^https?:\/\/[^\s/]\S*$/i.test(v.onlineUrl.trim())) {
    errors.onlineUrl = "https:// から始まるURLを入力してください";
  }
  const capacity = Number(v.capacity);
  if (!v.unlimited && !(Number.isInteger(capacity) && capacity >= 1 && capacity <= CAPACITY_MAX)) {
    errors.capacity = `定員は1〜${CAPACITY_MAX}人で入力してください`;
  }
  if (!v.description.trim()) errors.description = "説明を入力してください";
  return errors;
}

function toRequest(v: Values): EventRequest {
  return {
    title: v.title, description: v.description, category: v.category,
    startsAt: fromInput(v.start), endsAt: fromInput(v.end), inviteOnly: v.inviteOnly, online: v.online,
    ...(v.online ? { onlineUrl: v.onlineUrl } : { prefecture: v.prefecture, place: v.place }),
    ...(v.unlimited ? {} : { capacity: Number(v.capacity) }),
  };
}

export function NewEventPage() {
  return <EventForm event={null} />;
}

export function EditEventPage() {
  const { id } = useParams();
  const { event, ...status } = useEvent(`/api/events/${id}`, useMe().id);
  if (!event) return <EventStatus {...status} />;
  if (!event.hosting || event.cancelled || isOver(event)) {
    return (
      <div className="empty">
        <p>{event.hosting ? "中止・終了したイベントは編集できません。" : "主催者だけが編集できます。"}</p>
        <Link className="button" to={`/events/${event.id}`}>
          イベントに戻る
        </Link>
      </div>
    );
  }
  return <EventForm event={event} />;
}

function EventForm({ event }: { event: EventResponse | null }) {
  const navigate = useNavigate();
  const { showError, clearError, showToast } = useFeedback();
  const [values, setValues] = useState(() => (event ? valuesOf(event) : newValues()));
  const [errors, setErrors] = useState<Errors>({});
  const [busy, setBusy] = useState(false);
  const image = useImage(event?.imageUrl ?? null, showError);
  const formRef = useRef<HTMLFormElement>(null);

  const set = <K extends keyof Values>(name: K, value: Values[K]) => setValues((prev) => ({ ...prev, [name]: value }));

  /** 入力欄の属性。誤りがあれば、その文章ともつなぐ */
  const text = (name: TextField) => ({
    id: `event-${name}`,
    name,
    value: values[name],
    onChange: (e: ChangeEvent<HTMLInputElement | HTMLSelectElement | HTMLTextAreaElement>) => set(name, e.target.value),
    "aria-invalid": errors[name] ? true : undefined,
    "aria-describedby": errors[name] ? `event-${name}-error` : undefined,
  });
  const errorOf = (name: TextField): ReactNode =>
    errors[name] && (
      <p className="error" id={`event-${name}-error`}>
        {errors[name]}
      </p>
    );

  // 誤りがあれば、一番上の欄に移る
  useEffect(() => {
    if (Object.keys(errors).length) formRef.current?.querySelector<HTMLElement>("[aria-invalid=true]")?.focus();
  }, [errors]);

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    clearError();
    const found = check(values, event);
    setErrors(found);
    if (Object.keys(found).length) return;
    setBusy(true);
    let saved: EventResponse;
    try {
      saved = await api<EventResponse>(event ? `/api/events/${event.id}` : "/api/events", {
        method: event ? "PUT" : "POST",
        body: toRequest(values),
      });
    } catch (e) {
      showError(errorMessage(e));
      setBusy(false);
      return;
    }
    let message = event ? "変更を保存しました" : saved.inviteOnly ? "投稿しました。招待リンクを送りましょう" : "投稿しました";
    try {
      await image.save(saved.id);
    } catch {
      // イベントは保存できているので、もう一度投稿させない(2つできてしまう)
      message = "保存しましたが、画像は変えられませんでした。編集からもう一度選んでください";
    }
    navigate(`/events/${saved.id}`, { replace: event !== null });
    showToast(message);
  };

  return (
    <div className="narrow">
      <h1>{event ? "イベントを編集" : "イベントを投稿"}</h1>
      <form className="sheet form" ref={formRef} onSubmit={submit} noValidate>
        <fieldset>
          <legend>公開範囲</legend>
          <div className="choices">
            <label className="choice">
              <input type="radio" name="inviteOnly" checked={!values.inviteOnly} onChange={() => set("inviteOnly", false)} />
              <span>
                全員に公開<small>一覧と検索に出ます</small>
              </span>
            </label>
            <label className="choice for-invite">
              <input type="radio" name="inviteOnly" checked={values.inviteOnly} onChange={() => set("inviteOnly", true)} />
              <span>
                招待した人だけ<small>招待リンクを開いた人だけが見られます</small>
              </span>
            </label>
          </div>
        </fieldset>
        <div className="field">
          <label htmlFor="event-title">タイトル</label>
          <input {...text("title")} maxLength={TITLE_MAX} />
          {errorOf("title")}
          <small>{TITLE_MAX}字まで</small>
        </div>
        <div className="field">
          <label htmlFor="event-category">カテゴリ</label>
          <select
            id="event-category"
            name="category"
            value={values.category}
            onChange={(e) => set("category", e.target.value as Category)}
          >
            {Object.entries(CATEGORIES).map(([value, name]) => (
              <option key={value} value={value}>
                {name}
              </option>
            ))}
          </select>
        </div>
        <div className="row">
          <div className="field">
            <label htmlFor="event-start">開始</label>
            <input type="datetime-local" {...text("start")} />
            {errorOf("start")}
          </div>
          <div className="field">
            <label htmlFor="event-end">終了</label>
            <input type="datetime-local" {...text("end")} />
            {errorOf("end")}
          </div>
        </div>
        <fieldset>
          <legend>開催形式</legend>
          <div className="choices">
            <label className="choice">
              <input type="radio" name="online" checked={!values.online} onChange={() => set("online", false)} />
              会場で開く
            </label>
            <label className="choice">
              <input type="radio" name="online" checked={values.online} onChange={() => set("online", true)} />
              オンラインで開く
            </label>
          </div>
        </fieldset>
        {values.online ? (
          <div className="field">
            <label htmlFor="event-onlineUrl">参加URL</label>
            <input type="url" {...text("onlineUrl")} maxLength={500} placeholder="https://" />
            {errorOf("onlineUrl")}
            <small>参加する人と、あなただけに表示します</small>
          </div>
        ) : (
          <div className="row">
            <div className="field">
              <label htmlFor="event-prefecture">都道府県</label>
              <select {...text("prefecture")}>
                {PREFECTURES.map((name) => (
                  <option key={name}>{name}</option>
                ))}
              </select>
            </div>
            <div className="field">
              <label htmlFor="event-place">住所・会場名</label>
              <input {...text("place")} maxLength={200} />
              {errorOf("place")}
            </div>
          </div>
        )}
        <div className="field">
          <label htmlFor="event-capacity">定員</label>
          <input
            type="number"
            inputMode="numeric"
            min={1}
            max={CAPACITY_MAX}
            {...text("capacity")}
            disabled={values.unlimited}
          />
          {errorOf("capacity")}
          <label className="check">
            <input type="checkbox" checked={values.unlimited} onChange={(e) => set("unlimited", e.target.checked)} />
            定員を決めない
          </label>
        </div>
        <div className="field">
          <label htmlFor="event-description">説明</label>
          <textarea rows={8} {...text("description")} maxLength={DESCRIPTION_MAX} />
          {errorOf("description")}
          <small>{DESCRIPTION_MAX}字まで</small>
        </div>
        <div className="field">
          <label htmlFor="event-image">画像（1枚、なくても投稿できます）</label>
          {image.preview && <img className="image-preview" src={image.preview} alt="選んだ画像" />}
          <input id="event-image" type="file" accept="image/jpeg,image/png" onChange={image.select} />
          <small>JPEGかPNG。撮影場所などの情報は、送る前に取り除きます</small>
          {image.preview && (
            <button type="button" className="text-button" onClick={image.remove}>
              画像を外す
            </button>
          )}
        </div>
        <div className="form-foot">
          <Link to={event ? `/events/${event.id}` : "/"}>やめる</Link>
          <button type="submit" className="button primary" disabled={busy || image.preparing}>
            {busy ? "送信中…" : event ? "変更を保存する" : "投稿する"}
          </button>
        </div>
      </form>
    </div>
  );
}

/** 画像の選択。送るのは、イベントを保存したあとの save() */
function useImage(currentUrl: string | null, onError: (message: string) => void) {
  const [chosen, setChosen] = useState<{ blob: Blob; url: string } | null>(null);
  const [removed, setRemoved] = useState(false);
  const [preparing, setPreparing] = useState(false);

  useEffect(() => {
    if (!chosen) return;
    return () => URL.revokeObjectURL(chosen.url);
  }, [chosen]);

  const select = async (e: ChangeEvent<HTMLInputElement>) => {
    const input = e.target;
    const file = input.files?.[0];
    if (!file) return;
    setPreparing(true);
    try {
      const blob = await prepareImage(file);
      setChosen({ blob, url: URL.createObjectURL(blob) });
    } catch (e) {
      onError(errorMessage(e));
    } finally {
      // 外したあとに同じファイルを選び直せるように、空に戻す
      input.value = "";
      setPreparing(false);
    }
  };
  const remove = () => {
    setChosen(null);
    setRemoved(true);
  };
  const save = async (eventId: string) => {
    const path = `/api/events/${eventId}/image`;
    if (chosen) {
      const form = new FormData();
      form.append("image", chosen.blob, "image");
      await api(path, { method: "PUT", form });
    } else if (removed && currentUrl) {
      await api(path, { method: "DELETE" });
    }
  };
  return { preview: chosen?.url ?? (removed ? null : currentUrl), preparing, select, remove, save };
}
