// 画面の見本。データは仮で、ページを読み直すと元に戻る（通信はしない）
"use strict";

const $ = (selector) => document.querySelector(selector);
const main = $("#main");
const esc = (value) => String(value ?? "").replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`);

// ===== 仮のデータ =====
const CATEGORIES = ["音楽", "スポーツ", "勉強会", "地域", "その他"];
const PREFECTURES = "北海道 青森県 岩手県 宮城県 秋田県 山形県 福島県 茨城県 栃木県 群馬県 埼玉県 千葉県 東京都 神奈川県 新潟県 富山県 石川県 福井県 山梨県 長野県 岐阜県 静岡県 愛知県 三重県 滋賀県 京都府 大阪府 兵庫県 奈良県 和歌山県 鳥取県 島根県 岡山県 広島県 山口県 徳島県 香川県 愛媛県 高知県 福岡県 佐賀県 長崎県 熊本県 大分県 宮崎県 鹿児島県 沖縄県".split(" ");
const USERS = { misaki: "みさき", kenta: "けんた", yui: "ゆい", sota: "そうた", aoi: "あおい" };
const PAGE_SIZE = 6;

const pad = (n) => String(n).padStart(2, "0");
const iso = (d) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
/** 今日から days 日後の時刻。いつ開いても「これからのイベント」になる */
function at(days, time) {
  const d = new Date();
  d.setDate(d.getDate() + days);
  const [h, m] = time.split(":");
  d.setHours(h, m, 0, 0);
  return iso(d);
}

// others はこの見本の5人以外の参加者の人数
const events = [
  { id: 1, title: "はじめてのReact もくもく会", category: "勉強会", host: "kenta", start: at(2, "13:00"), end: at(2, "17:00"), pref: "東京都", place: "渋谷区 コワーキング青葉 3階", capacity: 12, others: 7, joined: ["yui", "sota"], image: "study",
    description: "Reactを触り始めた人が集まって、それぞれの作業を進める会です。\n\n途中で30分だけ、困っているところを見せ合う時間を取ります。質問だけの参加もどうぞ。\n\n持ち物：ノートPCと充電器（電源は全席にあります）",
    comments: [
      { id: 1, user: "misaki", text: "途中からの参加でも大丈夫ですか？", when: "昨日 20:14" },
      { id: 2, user: "kenta", text: "大丈夫です。15時から見せ合う時間なので、それまでに来てもらえるとちょうどいいです。", when: "昨日 21:02" }] },
  { id: 2, title: "朝の河川敷ランニング 5km", category: "スポーツ", host: "aoi", start: at(2, "07:00"), end: at(2, "08:30"), pref: "神奈川県", place: "川崎市 多摩川緑地 管理棟前", capacity: null, others: 4, joined: ["misaki"], description: "1km 7分くらいのゆっくりしたペースで走ります。雨の日は中止にします。", comments: [] },
  { id: 3, title: "アコースティックギターの小さな演奏会", category: "音楽", host: "yui", start: at(4, "18:30"), end: at(4, "20:30"), pref: "京都府", place: "京都市左京区 喫茶みどり", capacity: 20, others: 20, joined: [], image: "music", description: "4人の弾き手が3曲ずつ演奏します。ワンドリンクの注文をお願いします。", comments: [] },
  { id: 4, title: "SQLの実行計画を読む勉強会", category: "勉強会", host: "sota", start: at(5, "20:00"), end: at(5, "21:30"), online: true, url: "https://meet.example.com/sql-plan", capacity: 50, others: 18, joined: ["misaki"], description: "遅いSQLを1つ持ち寄って、実行計画を一緒に読みます。", comments: [] },
  { id: 5, title: "商店街の大掃除と豚汁", category: "地域", host: "aoi", start: at(5, "09:00"), end: at(5, "12:00"), pref: "埼玉県", place: "川越市 みなみ通り商店街 集会所", capacity: 30, others: 11, joined: [], image: "town", description: "掃除のあとに豚汁を食べます。軍手はこちらで用意します。", comments: [] },
  { id: 6, title: "フットサル 初心者歓迎", category: "スポーツ", host: "sota", start: at(7, "19:00"), end: at(7, "21:00"), pref: "大阪府", place: "大阪市北区 梅田フットサルコート", capacity: 10, others: 6, joined: [], cancelled: true, description: "コートの都合で中止になりました。", comments: [] },
  { id: 7, title: "読み終わった本の交換会", category: "その他", host: "yui", start: at(9, "14:00"), end: at(9, "16:00"), pref: "福岡県", place: "福岡市中央区 市民センター 第2会議室", capacity: 15, others: 5, joined: [], description: "読み終わった本を1冊から持ち寄って、ほしい本と交換します。", comments: [] },
  { id: 8, title: "ウクレレを弾いてみる会", category: "音楽", host: "aoi", start: at(12, "10:30"), end: at(12, "12:00"), pref: "東京都", place: "世田谷区 区民会館 音楽室", capacity: 8, others: 7, joined: [], description: "楽器は貸し出します。1曲を弾けるところまで練習します。", comments: [] },
  { id: 9, title: "ゆいさんの送別会", category: "その他", host: "kenta", start: at(6, "18:00"), end: at(6, "21:00"), pref: "東京都", place: "新宿区 和食処 ひなた 2階", capacity: 16, others: 8, joined: ["sota"], invite: "k7Qm2xVt9RbLw4Zn",
    description: "ゆいさんの転職を、みんなで送り出します。本人には内緒です。\n\n会費は4,500円で、当日に集めます。食べられないものがあればコメントに書いてください。", comments: [{ id: 3, user: "sota", text: "花束は僕が用意します。", when: "今日 09:30" }] },
];

const COVERS = {
  study: '<rect width="400" height="200" fill="#cfe3db"/><path d="M0 150h400v50H0z" fill="#1d5b4a"/><rect x="92" y="78" width="96" height="62" rx="4" fill="#17211e"/><rect x="99" y="85" width="82" height="48" fill="#f7f9f8"/><path d="M78 142h124l8 8H70z" fill="#55645f"/><path d="M108 97h40M108 108h60M108 119h30" stroke="#1d5b4a" stroke-width="4"/><path d="M262 112h38v32a8 8 0 0 1-8 8h-22a8 8 0 0 1-8-8z" fill="#fff"/><path d="M300 119h8a8 8 0 0 1 0 18h-8" fill="none" stroke="#fff" stroke-width="5"/>',
  music: '<rect width="400" height="200" fill="#2b3a55"/><circle cx="200" cy="112" r="58" fill="#d99a4e"/><circle cx="200" cy="112" r="20" fill="#2b1d12"/><path d="M192 0h16v96h-16z" fill="#5b3a20"/><path d="M195 0v150M200 0v150M205 0v150" stroke="#f3e6d0" stroke-width="1.5"/><path d="M180 146h40v7h-40z" fill="#5b3a20"/>',
  town: '<rect width="400" height="200" fill="#c9dcec"/><path d="M0 160h400v40H0z" fill="#8a9590"/><path d="M30 70h100v90H30z" fill="#f2efe6"/><path d="M24 70h112v20H24z" fill="#b3543a"/><path d="M150 52h100v108H150z" fill="#e3e9e6"/><path d="M144 74h112v20H144z" fill="#1d5b4a"/><path d="M270 78h100v82H270z" fill="#f2efe6"/><path d="M264 78h112v20H264z" fill="#c9962f"/><path d="M66 110h28v50H66zM186 110h28v50h-28zM306 112h28v48h-28z" fill="#3d4a52"/>',
};
const cover = (name, cls) => `<img class="${cls}" alt="" src="data:image/svg+xml,${encodeURIComponent(`<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 400 200">${COVERS[name]}</svg>`)}">`;

// ===== 状態 =====
let me = null; // ログイン中の人。null ならログインなし
const opened = new Set(); // 今のリンクで開いた招待制イベント
const filters = { q: "", period: "", pref: "", category: "" };
let shown = PAGE_SIZE;
let returnTo = "#/";

const date = (s) => new Date(s);
const WEEK = "日月火水木金土";
const dayText = (d) => `${d.getMonth() + 1}月${d.getDate()}日（${WEEK[d.getDay()]}）`;
const time = (s) => s.slice(11, 16);
const count = (e) => e.others + e.joined.length;
const isFull = (e) => e.capacity !== null && count(e) >= e.capacity;
const isHost = (e) => me !== null && e.host === me;
const isJoined = (e) => me !== null && e.joined.includes(me);
const isOver = (e) => date(e.end) < new Date();
const canSee = (e) => !e.invite || isHost(e) || isJoined(e) || opened.has(e.id);
const placeText = (e) => (e.online ? "オンライン" : `${e.pref} ${e.place}`);
const timeRange = (e) => e.start.slice(0, 10) === e.end.slice(0, 10)
  ? `${time(e.start)}〜${time(e.end)}`
  : `${time(e.start)}〜${dayText(date(e.end))} ${time(e.end)}`;
const inviteUrl = (e) => `https://example.com/invite/${e.invite}`;
const avatar = (id) => `<span class="avatar" aria-hidden="true">${esc(USERS[id][0])}</span>`;

function seatText(e) {
  if (e.cancelled) return '<span class="state cancelled">中止</span>';
  if (isOver(e)) return "<span>終了</span>";
  if (isFull(e)) return '<span class="state full">満席</span>';
  return `<span>${e.capacity === null ? `${count(e)}人が参加` : `残り${e.capacity - count(e)}席`}</span>`;
}

// ===== お知らせ・確認 =====
let toastTimer;
function toast(text) {
  $("#toast").textContent = text;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => { $("#toast").textContent = ""; }, 3500);
}
function confirmDialog(title, text, yes, action) {
  $("#confirm-title").textContent = title;
  $("#confirm-text").textContent = text;
  $("#confirm-yes").textContent = yes;
  $("#confirm-yes").onclick = () => { $("#confirm").close(); action(); };
  $("#confirm-no").onclick = () => $("#confirm").close();
  $("#confirm").showModal();
}
async function copy(text) {
  try {
    await navigator.clipboard.writeText(text);
    toast("リンクをコピーしました");
  } catch {
    toast("コピーできませんでした。リンクを選んでコピーしてください");
  }
}

// ===== 一覧 =====
function noticeHtml(e) {
  return `<li class="notice ${e.cancelled ? "off" : ""}">
    <div>
      <h3><a href="#/events/${e.id}">${esc(e.title)}</a></h3>
      <div class="facts"><span class="time">${timeRange(e)}</span><span>${esc(placeText(e))}</span></div>
      <div class="facts">${e.invite ? '<span class="state invite">招待制</span>' : ""}<span>${e.category}</span>${seatText(e)}${isJoined(e) ? '<span class="state">参加予定</span>' : ""}${isHost(e) ? '<span class="state">主催</span>' : ""}</div>
    </div>
    ${e.image ? cover(e.image, "thumb") : ""}
  </li>`;
}
function daysHtml(list) {
  const days = new Map();
  for (const e of list) {
    const key = e.start.slice(0, 10);
    days.set(key, [...(days.get(key) ?? []), e]);
  }
  return [...days].map(([key, items]) => {
    const d = date(`${key}T00:00`);
    return `<section class="day"><h2 class="day-date"><b>${d.getMonth() + 1}/${d.getDate()}</b><span>${WEEK[d.getDay()]}曜日</span></h2><ul class="notices">${items.map(noticeHtml).join("")}</ul></section>`;
  }).join("");
}
const byStart = (a, b) => a.start.localeCompare(b.start) || a.id - b.id;

function findEvents() {
  const limit = new Date();
  limit.setHours(23, 59, 59, 999);
  limit.setDate(limit.getDate() + Number(filters.period || 0));
  const words = filters.q.toLowerCase().split(/\s+/).filter(Boolean);
  return events.filter((e) => !e.invite && !isOver(e)
    && words.every((w) => `${e.title} ${e.description} ${placeText(e)}`.toLowerCase().includes(w))
    && (!filters.period || date(e.start) <= limit)
    && (!filters.pref || (filters.pref === "online" ? e.online : e.pref === filters.pref))
    && (!filters.category || e.category === filters.category)).sort(byStart);
}
function renderResults() {
  const list = findEvents();
  const filtered = Object.values(filters).some(Boolean);
  $("#results").innerHTML = `
    <div class="result-line"><span role="status">${list.length}件のイベント</span>${filtered ? '<button type="button" class="text-button" data-act="clear">条件をクリア</button>' : ""}</div>
    ${list.length ? daysHtml(list.slice(0, shown)) : `<div class="empty"><p>条件に合うイベントはありません。</p><button type="button" class="button" data-act="clear">条件をクリアして全部見る</button></div>`}
    ${list.length > shown ? '<div class="more"><button type="button" class="button" data-act="more">もっと見る</button></div>' : ""}`;
}
const options = (list, selected) => list.map((v) => `<option ${v === selected ? "selected" : ""}>${v}</option>`).join("");

function listPage() {
  main.innerHTML = `
    <h1>これからのイベント</h1>
    <form class="filters" role="search" id="filters">
      <label>キーワード<input type="search" name="q" value="${esc(filters.q)}" placeholder="タイトル、説明、会場"></label>
      <label>期間<select name="period"><option value="">すべて</option><option value="7">7日以内</option><option value="30">30日以内</option></select></label>
      <label>場所<select name="pref"><option value="">すべて</option><option value="online">オンライン</option>${options(PREFECTURES)}</select></label>
      <label>カテゴリ<select name="category"><option value="">すべて</option>${options(CATEGORIES)}</select></label>
    </form>
    <div id="results"></div>`;
  const form = $("#filters");
  for (const name of ["period", "pref", "category"]) form.elements[name].value = filters[name];
  form.addEventListener("input", (ev) => { filters[ev.target.name] = ev.target.value.trim(); shown = PAGE_SIZE; renderResults(); });
  form.addEventListener("submit", (ev) => ev.preventDefault());
  renderResults();
}

// ===== 詳細 =====
function actionHtml(e) {
  if (e.cancelled) return '<button class="button wide" disabled>このイベントは中止です</button>';
  if (isOver(e)) return '<button class="button wide" disabled>終了しました</button>';
  if (isHost(e)) return `<div class="host-actions"><a class="button wide" href="#/events/${e.id}/edit">編集する</a><button type="button" class="button danger wide" data-act="cancel-event" data-id="${e.id}">イベントを中止する</button></div>`;
  if (isJoined(e)) return `<p class="notice-line">参加予定です</p><button type="button" class="button wide" data-act="leave" data-id="${e.id}">参加を取り消す</button>`;
  if (isFull(e)) return '<button class="button wide" disabled>満席です</button><p class="small muted">取り消しが出ると、また参加できるようになります。</p>';
  if (!me) return '<a class="button primary wide" href="#/login">ログインして参加する</a>';
  return `<button type="button" class="button primary wide" data-act="join" data-id="${e.id}">参加する</button>`;
}
function detailPage(e) {
  const start = date(e.start);
  const member = isHost(e) || isJoined(e);
  main.innerHTML = `
    <div class="detail">
      <header class="sheet head ${e.invite ? "invited" : ""}">
        ${e.invite ? `<p class="invite-from">${isHost(e) ? "招待した人だけに公開しています" : `${esc(USERS[e.host])}さんからの招待です`}</p>` : ""}
        ${e.cancelled ? '<p class="notice-line cancelled">このイベントは中止になりました。</p>' : ""}
        ${e.image ? cover(e.image, "cover") : ""}
        <h1>${esc(e.title)}</h1>
        <div class="host">${avatar(e.host)}<span>主催：${esc(USERS[e.host])}</span><span class="muted">${e.category}</span></div>
      </header>
      <article class="sheet body">
        <p class="description">${esc(e.description)}</p>
        ${isHost(e) ? `<h2>参加者 ${count(e)}人</h2><ul class="people">${e.joined.map((id) => `<li>${avatar(id)}${esc(USERS[id])}</li>`).join("")}${e.others ? `<li class="muted">ほか${e.others}人</li>` : ""}</ul>` : ""}
        <h2>コメント</h2>
        ${e.comments.length ? `<ul class="comments">${e.comments.map((c) => `<li>${avatar(c.user)}<div><div class="comment-head"><b>${esc(USERS[c.user])}</b>${c.user === e.host ? '<span class="by-host">主催者</span>' : ""}<span class="muted">${c.when}</span>${c.user === me ? `<button type="button" class="text-button" data-act="delete-comment" data-id="${e.id}" data-comment="${c.id}">削除</button>` : ""}</div><p>${esc(c.text)}</p></div></li>`).join("")}</ul>` : '<p class="muted">まだコメントはありません。気になることを主催者に聞けます。</p><br>'}
        ${me ? `<form id="comment-form"><label for="comment">コメントを書く</label><textarea id="comment" rows="3" maxlength="500" required></textarea><div class="form-foot"><span class="small muted" id="comment-count">あと500字</span><button class="button primary">コメントする</button></div></form>` : '<p><a href="#/login">ログイン</a>するとコメントできます。</p>'}
      </article>
      <aside class="side">
        <div class="ticket">
          <div class="ticket-date"><b>${start.getMonth() + 1}/${start.getDate()}</b><span>${WEEK[start.getDay()]}曜日</span></div>
          <dl>
            <dt>時間</dt><dd>${timeRange(e)}</dd>
            <dt>場所</dt><dd>${esc(placeText(e))}</dd>
            ${e.online ? `<dt>参加URL</dt><dd>${member ? `<a href="${esc(e.url)}" target="_blank" rel="noopener noreferrer">${esc(e.url)}</a>` : '<span class="muted">参加すると表示されます</span>'}</dd>` : ""}
            <dt>参加</dt><dd>${e.capacity === null ? `${count(e)}人（定員なし）` : `${count(e)} / ${e.capacity}人`}</dd>
          </dl>
          <div class="action">${actionHtml(e)}</div>
        </div>
        ${e.invite ? (isHost(e) ? `
        <div class="invite-box">
          <h2>招待リンク</h2>
          <p class="small">このリンクを知っている人は、誰でもイベントを見られます。</p>
          <div class="link-row"><input readonly id="invite-link" aria-label="招待リンク" value="${inviteUrl(e)}"><button type="button" class="button" data-act="copy" data-link="${inviteUrl(e)}">コピー</button></div>
          <button type="button" class="text-button" data-act="renew" data-id="${e.id}">リンクを作り直す</button>
        </div>` : "") : `<button type="button" class="button" data-act="copy" data-link="https://example.com/events/${e.id}">イベントのリンクをコピー</button>`}
      </aside>
    </div>`;
  $("#comment")?.addEventListener("input", (ev) => { $("#comment-count").textContent = `あと${500 - ev.target.value.length}字`; });
  $("#comment-form")?.addEventListener("submit", (ev) => {
    ev.preventDefault();
    const text = $("#comment").value.trim();
    if (!text) return;
    e.comments.push({ id: Date.now(), user: me, text, when: "たった今" });
    detailPage(e);
    toast("コメントしました");
  });
}

// ===== 投稿・編集 =====
function formPage(e) {
  const v = e ?? { capacity: 10, start: at(7, "13:00"), end: at(7, "15:00"), pref: "東京都" };
  main.innerHTML = `
    <div class="narrow">
      <h1>${e ? "イベントを編集" : "イベントを投稿"}</h1>
      <form class="sheet form" id="event-form" novalidate>
        <fieldset><legend>公開範囲</legend><div class="choices">
          <label class="choice"><input type="radio" name="visibility" value="public" ${v.invite ? "" : "checked"}><span>全員に公開<small>一覧と検索に出ます</small></span></label>
          <label class="choice for-invite"><input type="radio" name="visibility" value="invite" ${v.invite ? "checked" : ""}><span>招待した人だけ<small>招待リンクを開いた人だけが見られます</small></span></label>
        </div></fieldset>
        <div class="field"><label for="f-title">タイトル</label><input id="f-title" name="title" maxlength="100" value="${esc(v.title)}"><small>100字まで</small></div>
        <div class="field"><label for="f-category">カテゴリ</label><select id="f-category" name="category">${options(CATEGORIES, v.category)}</select></div>
        <div class="row">
          <div class="field"><label for="f-start">開始</label><input id="f-start" type="datetime-local" name="start" value="${v.start}"></div>
          <div class="field"><label for="f-end">終了</label><input id="f-end" type="datetime-local" name="end" value="${v.end}"></div>
        </div>
        <fieldset><legend>開催形式</legend><div class="choices">
          <label class="choice"><input type="radio" name="format" value="venue" ${v.online ? "" : "checked"}>会場で開く</label>
          <label class="choice"><input type="radio" name="format" value="online" ${v.online ? "checked" : ""}>オンラインで開く</label>
        </div></fieldset>
        <div class="row" id="venue-fields">
          <div class="field"><label for="f-pref">都道府県</label><select id="f-pref" name="pref">${options(PREFECTURES, v.pref)}</select></div>
          <div class="field"><label for="f-place">住所・会場名</label><input id="f-place" name="place" maxlength="200" value="${esc(v.place)}"></div>
        </div>
        <div class="field" id="online-fields"><label for="f-url">参加URL</label><input id="f-url" type="url" name="url" value="${esc(v.url)}" placeholder="https://"><small>参加した人と、あなただけに表示します</small></div>
        <div class="field"><label for="f-capacity">定員</label><input id="f-capacity" type="number" name="capacity" min="1" max="1000" inputmode="numeric" value="${v.capacity ?? ""}"><label class="check"><input type="checkbox" name="unlimited" ${v.capacity === null ? "checked" : ""}>定員を決めない</label></div>
        <div class="field"><label for="f-description">説明</label><textarea id="f-description" name="description" rows="8" maxlength="2000">${esc(v.description)}</textarea><small>2000字まで</small></div>
        <div class="field"><label for="f-image">画像（1枚、なくても投稿できます）</label><input id="f-image" type="file" accept="image/jpeg,image/png"><small>JPEGかPNG、5MBまで。この見本では保存されません</small></div>
        <div class="form-foot"><a href="${e ? `#/events/${e.id}` : "#/"}">やめる</a><button class="button primary">${e ? "変更を保存する" : "投稿する"}</button></div>
      </form>
    </div>`;
  const form = $("#event-form");
  const f = form.elements;
  const sync = () => {
    $("#venue-fields").hidden = f.format.value !== "venue";
    $("#online-fields").hidden = f.format.value !== "online";
    f.capacity.disabled = f.unlimited.checked;
  };
  form.addEventListener("change", sync);
  sync();
  form.addEventListener("submit", (ev) => {
    ev.preventDefault();
    form.querySelectorAll(".error").forEach((n) => n.remove());
    form.querySelectorAll("[aria-invalid]").forEach((n) => { n.removeAttribute("aria-invalid"); n.removeAttribute("aria-describedby"); });
    const online = f.format.value === "online";
    const capacity = f.unlimited.checked ? null : Number(f.capacity.value);
    const errors = [];
    if (!f.title.value.trim()) errors.push([f.title, "タイトルを入力してください"]);
    if (!f.start.value) errors.push([f.start, "開始日時を入力してください"]);
    else if (!e && date(f.start.value) < new Date()) errors.push([f.start, "これからの日時にしてください"]);
    if (!f.end.value || f.end.value <= f.start.value) errors.push([f.end, "終了は開始より後にしてください"]);
    if (!online && !f.place.value.trim()) errors.push([f.place, "住所か会場名を入力してください"]);
    if (online && !/^https?:\/\/\S+$/.test(f.url.value.trim())) errors.push([f.url, "https:// から始まるURLを入力してください"]);
    if (capacity !== null && !(Number.isInteger(capacity) && capacity >= 1 && capacity <= 1000)) errors.push([f.capacity, "定員は1〜1000人で入力してください"]);
    else if (e && capacity !== null && capacity < count(e)) errors.push([f.capacity, `すでに${count(e)}人が参加しています。${count(e)}人以上にしてください`]);
    if (!f.description.value.trim()) errors.push([f.description, "説明を入力してください"]);
    for (const [input, text] of errors) {
      const p = Object.assign(document.createElement("p"), { className: "error", id: `${input.id}-error`, textContent: text });
      input.setAttribute("aria-invalid", "true");
      input.setAttribute("aria-describedby", p.id);
      input.after(p);
    }
    if (errors.length) { errors[0][0].focus(); return; }
    const saved = e ?? { id: Math.max(...events.map((x) => x.id)) + 1, host: me, others: 0, joined: [], comments: [] };
    Object.assign(saved, {
      title: f.title.value.trim(), category: f.category.value, start: f.start.value, end: f.end.value, online, capacity,
      pref: online ? "" : f.pref.value, place: online ? "" : f.place.value.trim(), url: online ? f.url.value.trim() : "",
      description: f.description.value.trim(), invite: f.visibility.value === "invite" ? saved.invite || newCode() : null,
    });
    if (!e) events.push(saved);
    location.hash = `#/events/${saved.id}`;
    toast(e ? "変更を保存しました" : saved.invite ? "投稿しました。招待リンクを送りましょう" : "投稿しました");
  });
}
const newCode = () => Array.from(crypto.getRandomValues(new Uint8Array(16)), (n) => "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789"[n % 56]).join("");

// ===== マイページ・ログイン・設定 =====
function myPage(tab) {
  const hosting = tab === "hosting";
  const list = events.filter((e) => (hosting ? isHost(e) : isJoined(e))).sort(byStart);
  main.innerHTML = `<h1>マイページ</h1>
    <nav class="tabs" aria-label="イベントの種類"><a href="#/me/events" ${hosting ? "" : "aria-current=page"}>参加するイベント</a><a href="#/me/events/hosting" ${hosting ? "aria-current=page" : ""}>主催するイベント</a></nav>
    ${list.length ? daysHtml(list) : hosting
      ? '<div class="empty"><p>主催するイベントはまだありません。</p><a class="button" href="#/events/new">イベントを投稿する</a></div>'
      : '<div class="empty"><p>参加するイベントはまだありません。</p><a class="button" href="#/">イベントを探す</a></div>'}`;
}
function loginPage(register) {
  main.innerHTML = `<div class="narrow">
    <nav class="tabs" aria-label="ログインと登録"><a href="#/login" ${register ? "" : "aria-current=page"}>ログイン</a><a href="#/register" ${register ? "aria-current=page" : ""}>新規登録</a></nav>
    <form class="sheet form" id="login-form">
      ${register ? '<div class="field"><label for="l-name">表示名</label><input id="l-name" maxlength="50" autocomplete="nickname"><small>主催者名やコメントに表示します。50字まで</small></div>' : ""}
      <div class="field"><label for="l-mail">メールアドレス</label><input id="l-mail" type="email" autocomplete="off"></div>
      <div class="field"><label for="l-pass">パスワード</label><input id="l-pass" type="password" autocomplete="off">${register ? "<small>8文字以上。登録すると、確認のメールを送ります</small>" : ""}</div>
      <button class="button primary">${register ? "登録する" : "ログインする"}</button>
      ${register ? "" : '<a class="small" href="#/login">パスワードを忘れた</a>'}
      <p class="small muted">この見本では、何も入力しなくても進めます。本物のパスワードは入れないでください。</p>
    </form></div>`;
  $("#login-form").addEventListener("submit", (ev) => {
    ev.preventDefault();
    me = "misaki";
    const same = location.hash === returnTo;
    location.hash = returnTo;
    if (same) render();
    toast(register ? "登録しました" : "ログインしました");
  });
}
function settingsPage() {
  const dark = document.documentElement.dataset.theme === "dark";
  main.innerHTML = `<div class="narrow stack"><h1>設定</h1>
    <form class="sheet form" data-demo><h2>プロフィール</h2><div class="host">${avatar(me)}<button type="button" class="button">アイコンを変える</button></div><div class="field"><label for="s-name">表示名</label><input id="s-name" maxlength="50" value="${esc(USERS[me])}"></div><div><button class="button primary">保存する</button></div></form>
    <form class="sheet form" data-demo><h2>メールアドレス</h2><div class="field"><label for="s-mail">新しいメールアドレス</label><input id="s-mail" type="email" autocomplete="off"><small>確認のメールのリンクを開くと変わります</small></div><div><button class="button">確認メールを送る</button></div></form>
    <form class="sheet form" data-demo><h2>パスワード</h2><div class="field"><label for="s-old">今のパスワード</label><input id="s-old" type="password" autocomplete="off"></div><div class="field"><label for="s-new">新しいパスワード</label><input id="s-new" type="password" autocomplete="off"></div><div><button class="button">パスワードを変える</button></div></form>
    <section class="sheet form"><h2>画面の明るさ</h2><label class="check"><input type="checkbox" id="s-dark" ${dark ? "checked" : ""}>暗い画面にする</label></section>
    <section class="sheet form"><h2>アカウントの削除</h2><p class="small">主催するイベントと、参加の記録、コメントも消えます。</p><div><button type="button" class="button danger">アカウントを削除する</button></div></section></div>`;
  $("#s-dark").addEventListener("change", (ev) => { document.documentElement.dataset.theme = ev.target.checked ? "dark" : "light"; });
  main.querySelectorAll("[data-demo]").forEach((form) => form.addEventListener("submit", (ev) => { ev.preventDefault(); toast("この見本では保存されません"); }));
}
function notFoundPage() {
  main.innerHTML = '<div class="empty"><h1>ページが見つかりません</h1><p>リンクが新しくなったか、招待が必要なイベントかもしれません。</p><a class="button" href="#/">イベントを探す</a></div>';
}

// ===== 画面の切り替え =====
function render() {
  const path = location.hash.slice(1) || "/";
  const [, a, b, c] = path.split("/");
  $("#role").value = me ?? "guest";
  const link = (href, text, cls = "") => `<a href="#${href}" class="${cls}" ${path === href ? 'aria-current="page"' : ""}>${text}</a>`;
  $("#nav").innerHTML = me
    ? link("/me/events", "マイページ") + link("/settings", "設定") + '<button type="button" data-act="logout">ログアウト</button>' + link("/events/new", "投稿する", "post")
    : link("/login", "ログイン") + link("/register", "新規登録", "post");

  const needLogin = path === "/settings" || a === "me" || b === "new" || c === "edit";
  if (a !== "login" && a !== "register") returnTo = location.hash || "#/";
  if (needLogin && !me) return loginPage(false);
  if (path === "/") return listPage();
  if (a === "login" || a === "register") return loginPage(a === "register");
  if (path === "/settings") return settingsPage();
  if (a === "me") return myPage(c);
  if (path === "/events/new") return formPage(null);
  if (a === "invite") {
    const e = events.find((x) => x.invite && x.invite === b);
    if (!e) return notFoundPage();
    opened.add(e.id);
    return detailPage(e);
  }
  if (a === "events") {
    const e = events.find((x) => x.id === Number(b));
    if (!e || !canSee(e)) return notFoundPage();
    if (c === "edit") return isHost(e) ? formPage(e) : notFoundPage();
    return detailPage(e);
  }
  return notFoundPage();
}

document.addEventListener("click", (ev) => {
  const button = ev.target.closest("[data-act]");
  if (!button) return;
  const e = events.find((x) => x.id === Number(button.dataset.id));
  const actions = {
    more() { shown += PAGE_SIZE; renderResults(); },
    clear() { for (const k of Object.keys(filters)) filters[k] = ""; shown = PAGE_SIZE; listPage(); },
    copy() { copy(button.dataset.link); },
    logout() { me = null; opened.clear(); location.hash === "#/" ? render() : location.hash = "#/"; toast("ログアウトしました"); },
    join() { e.joined.push(me); detailPage(e); toast("参加を申し込みました"); },
    leave() { confirmDialog("参加を取り消しますか？", "席が空いていれば、もう一度参加できます。", "参加を取り消す", () => { e.joined = e.joined.filter((id) => id !== me); if (e.invite) opened.add(e.id); detailPage(e); toast("参加を取り消しました"); }); },
    "cancel-event"() { confirmDialog("イベントを中止しますか？", "参加者には「中止」と表示されます。元には戻せません。", "中止する", () => { e.cancelled = true; detailPage(e); toast("イベントを中止しました"); }); },
    renew() { confirmDialog("招待リンクを作り直しますか？", "今のリンクは使えなくなります。すでに参加した人は、そのまま見られます。", "作り直す", () => { e.invite = newCode(); opened.delete(e.id); detailPage(e); toast("新しい招待リンクを作りました"); }); },
    "delete-comment"() { confirmDialog("コメントを削除しますか？", "元には戻せません。", "削除する", () => { e.comments = e.comments.filter((c) => c.id !== Number(button.dataset.comment)); detailPage(e); toast("コメントを削除しました"); }); },
  };
  actions[button.dataset.act]();
});
$("#role").addEventListener("change", (ev) => { me = ev.target.value === "guest" ? null : ev.target.value; opened.clear(); render(); });
window.addEventListener("hashchange", () => { render(); window.scrollTo(0, 0); main.focus({ preventScroll: true }); });
render();
