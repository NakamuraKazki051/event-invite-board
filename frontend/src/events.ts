import type { EventSummary } from "./api-schema";

export type Category = EventSummary["category"];

/** カテゴリの画面での名前。並びは選択肢の順 */
export const CATEGORIES: Record<Category, string> = {
  MUSIC: "音楽",
  SPORTS: "スポーツ",
  STUDY: "勉強会",
  LOCAL: "地域",
  OTHER: "その他",
};

export const PREFECTURES =
  "北海道 青森県 岩手県 宮城県 秋田県 山形県 福島県 茨城県 栃木県 群馬県 埼玉県 千葉県 東京都 神奈川県 新潟県 富山県 石川県 福井県 山梨県 長野県 岐阜県 静岡県 愛知県 三重県 滋賀県 京都府 大阪府 兵庫県 奈良県 和歌山県 鳥取県 島根県 岡山県 広島県 山口県 徳島県 香川県 愛媛県 高知県 福岡県 佐賀県 長崎県 熊本県 大分県 宮崎県 鹿児島県 沖縄県".split(
    " ",
  );

// API の日時は UTC。イベントは日本で開くので、見る人の端末の設定によらず日本時間で出す
const formatter = new Intl.DateTimeFormat("ja-JP", {
  timeZone: "Asia/Tokyo",
  year: "numeric",
  month: "2-digit",
  day: "2-digit",
  hour: "2-digit",
  minute: "2-digit",
  weekday: "short",
  hourCycle: "h23",
});

/** 日本時間での日付・曜日・時刻 */
export function japanDate(iso: string) {
  const found = Object.fromEntries(formatter.formatToParts(new Date(iso)).map((p) => [p.type, p.value]));
  return {
    /** 2026-12-20 */
    day: `${found.year}-${found.month}-${found.day}`,
    /** 12/20 */
    shortDay: `${Number(found.month)}/${Number(found.day)}`,
    /** 日 */
    weekday: found.weekday,
    /** 13:00 */
    time: `${found.hour}:${found.minute}`,
  };
}

/** 「13:00〜15:00」。日をまたぐときは「22:00〜12月21日（月）05:00」 */
export function timeRange(event: { startsAt: string; endsAt: string }): string {
  const start = japanDate(event.startsAt);
  const end = japanDate(event.endsAt);
  if (start.day === end.day) return `${start.time}〜${end.time}`;
  return `${start.time}〜${end.shortDay.replace("/", "月")}日（${end.weekday}）${end.time}`;
}

/** 日時の入力欄(datetime-local)の値。日本時間 */
export function toInput(iso: string): string {
  const p = japanDate(iso);
  return `${p.day}T${p.time}`;
}

/** 入力欄の値(日本時間)を、API に送る UTC の日時にする */
export function fromInput(value: string): string {
  return new Date(`${value}:00+09:00`).toISOString();
}

export function placeText(event: { online: boolean; prefecture: string | null; place: string | null }): string {
  return event.online ? "オンライン" : `${event.prefecture} ${event.place}`;
}

export function isOver(event: { endsAt: string }, now: number = Date.now()): boolean {
  return Date.parse(event.endsAt) <= now;
}

export function isFull(event: { capacity: number | null; participantCount: number }): boolean {
  return event.capacity !== null && event.participantCount >= event.capacity;
}

/** 開始の日(日本時間)ごとにまとめる。並びは変えない */
export function groupByDay(events: EventSummary[]) {
  const days = new Map<string, EventSummary[]>();
  for (const event of events) {
    const { day } = japanDate(event.startsAt);
    const list = days.get(day);
    if (list) list.push(event);
    else days.set(day, [event]);
  }
  return [...days].map(([day, items]) => ({ day, items }));
}

/** "2026-12" を by か月ずらす */
export function shiftMonth(month: string, by: number): string {
  const [year, number] = month.split("-").map(Number);
  return new Date(Date.UTC(year, number - 1 + by, 1)).toISOString().slice(0, 7);
}

/** カレンダーに並べる日。blanks は、1日の前に空ける日曜からのます目の数 */
export function monthDays(month: string) {
  const [year, number] = month.split("-").map(Number);
  const count = new Date(Date.UTC(year, number, 0)).getUTCDate();
  return {
    blanks: new Date(Date.UTC(year, number - 1, 1)).getUTCDay(),
    days: Array.from({ length: count }, (_, i) => `${month}-${String(i + 1).padStart(2, "0")}`),
  };
}
