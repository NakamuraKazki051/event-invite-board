import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { api, ApiError } from "../api";
import type { EventResponse } from "../api-schema";
import { EditEventPage, NewEventPage } from "./EventFormPage";
import { EventPage } from "./EventPage";
import { HomePage } from "./HomePage";
import { MyEventsPage } from "./MyEventsPage";

const showError = vi.fn();
const showToast = vi.fn();
const ME = { id: "u1", displayName: "アリス" };
let me: typeof ME | null = ME;
vi.mock("../api", async (original) => ({ ...(await original<typeof import("../api")>()), api: vi.fn() }));
vi.mock("../auth", () => ({ useAuth: () => ({ me, loading: false }), useMe: () => ME }));
vi.mock("../feedback", () => ({ useFeedback: () => ({ showError, showToast, clearError: vi.fn() }) }));

// コメントは Comments.test.tsx で確かめる
vi.mock("../components/Comments", () => ({ Comments: () => null }));

const later = (days: number, hours = 0) => new Date(Date.now() + days * 86400_000 + hours * 3600_000).toISOString();

function event(over: Partial<EventResponse> = {}): EventResponse {
  return {
    id: "7", title: "もくもく会", description: "説明です", category: "STUDY", startsAt: later(3), endsAt: later(3, 2),
    online: false, prefecture: "東京都", place: "青葉ビル", onlineUrl: null, capacity: 10, inviteOnly: false,
    inviteCode: null, cancelled: false, hosting: false, joined: false, waiting: false, bookmarked: false, hidden: false,
    waitlistCount: 0, waitlistPosition: null, participantCount: 3, imageUrl: null,
    host: { id: "u2", displayName: "けんた", iconUpdatedAt: null, bio: null }, ...over,
  };
}

function open(path: string) {
  render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route index element={<HomePage />} />
        <Route path="events/new" element={<NewEventPage />} />
        <Route path="events/:id" element={<EventPage />} />
        <Route path="events/:id/edit" element={<EditEventPage />} />
        <Route path="me/events" element={<MyEventsPage kind="JOINED" />} />
        <Route path="me/events/hosting" element={<p>主催したイベント</p>} />
        <Route path="invite/:code" element={<EventPage />} />
      </Routes>
    </MemoryRouter>,
  );
}

beforeEach(() => {
  vi.clearAllMocks();
  me = ME;
});

describe("一覧", () => {
  beforeEach(() => {
    vi.mocked(api).mockImplementation(async (path) => {
      const params = new URLSearchParams(path.split("?")[1]);
      if (params.get("q") === "無い") return { events: [], nextCursor: null, total: 0 };
      return params.get("cursor")
        ? { events: [event({ id: "8", title: "2ページ目" })], nextCursor: null, total: 2 }
        : { events: [event()], nextCursor: "c1", total: 2 };
    });
  });
  const lastParams = () => Object.fromEntries(new URLSearchParams(vi.mocked(api).mock.lastCall![0].split("?")[1]));

  it("続きを読み込む", async () => {
    open("/");
    await userEvent.click(await screen.findByRole("button", { name: "もっと見る" }));
    expect(await screen.findByRole("link", { name: "2ページ目" })).toBeTruthy();
    expect(screen.getByRole("link", { name: "もくもく会" }).getAttribute("href")).toBe("/events/7");
    expect(screen.queryByRole("button", { name: "もっと見る" })).toBeNull();
    expect(screen.getByRole("status").textContent).toBe("2件のイベント");
  });

  it("選んだ条件で絞り込み、URL の条件から始められる", async () => {
    open("/?days=7");
    await screen.findByRole("link", { name: "もくもく会" });
    expect(lastParams()).toEqual({ days: "7" });
    await userEvent.selectOptions(screen.getByLabelText("場所"), "大阪府");
    await waitFor(() => expect(lastParams()).toEqual({ days: "7", prefecture: "大阪府" }));
    await userEvent.selectOptions(screen.getByLabelText("場所"), "オンライン");
    await waitFor(() => expect(lastParams()).toEqual({ days: "7", online: "true" }));
  });

  it("キーワードは入力が止まってから1回だけ探し、条件をクリアできる", async () => {
    open("/");
    await screen.findByRole("link", { name: "もくもく会" });
    await userEvent.type(screen.getByLabelText("キーワード"), "無い");
    expect(await screen.findByText("条件に合うイベントはありません。")).toBeTruthy();
    expect(api).toHaveBeenCalledTimes(2);
    await userEvent.click(screen.getByRole("button", { name: "条件をクリア" }));
    expect(await screen.findByRole("link", { name: "もくもく会" })).toBeTruthy();
    expect(screen.getByLabelText<HTMLInputElement>("キーワード").value).toBe("");
  });
});

describe("詳細", () => {
  it("主催者でない人には、編集も招待リンクも出さない", async () => {
    vi.mocked(api).mockResolvedValue(event({ inviteOnly: true, online: true }));
    open("/invite/abc");
    expect(await screen.findByText("けんたさんからの招待です")).toBeTruthy();
    expect(api).toHaveBeenCalledWith("/api/invites/abc");
    expect(screen.getByText("参加すると表示されます")).toBeTruthy();
    expect(screen.queryByRole("link", { name: "編集する" })).toBeNull();
    expect(screen.queryByLabelText("招待リンク")).toBeNull();
  });

  it("主催者は、確かめてから中止できる", async () => {
    vi.mocked(api).mockImplementation(async (path) =>
      path.endsWith("/participants") ? [] : event({ hosting: true, cancelled: path.endsWith("/cancel") }),
    );
    open("/events/7");
    await userEvent.click(await screen.findByRole("button", { name: "イベントを中止する" }));
    expect(api).not.toHaveBeenCalledWith("/api/events/7/cancel", expect.anything());
    await userEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "中止する" }));
    expect(await screen.findByText("このイベントは中止になりました。")).toBeTruthy();
    expect(screen.queryByRole("link", { name: "編集する" })).toBeNull();
  });

  it("参加する人がいなければ、主催者は確かめてから削除できる", async () => {
    vi.mocked(api).mockImplementation(async (path) =>
      path.endsWith("/participants") ? [] : event({ hosting: true, participantCount: 0, cancelled: true }),
    );
    open("/events/7");
    await userEvent.click(await screen.findByRole("button", { name: "イベントを削除する" }));
    expect(api).not.toHaveBeenCalledWith("/api/events/7", { method: "DELETE" });
    await userEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "削除する" }));
    expect(api).toHaveBeenCalledWith("/api/events/7", { method: "DELETE" });
    expect(await screen.findByText("主催したイベント")).toBeTruthy();
  });

  it("参加する人がいるイベントには、削除のボタンを出さない", async () => {
    vi.mocked(api).mockImplementation(async (path) =>
      path.endsWith("/participants") ? [] : event({ hosting: true, participantCount: 2 }),
    );
    open("/events/7");
    expect(await screen.findByRole("button", { name: "イベントを中止する" })).toBeTruthy();
    expect(screen.queryByRole("button", { name: "イベントを削除する" })).toBeNull();
  });

  it("主催者は、招待リンクを作り直せる", async () => {
    vi.mocked(api).mockImplementation(async (path) =>
      path.endsWith("/participants")
        ? []
        : event({ hosting: true, inviteOnly: true, inviteCode: path.endsWith("/invite-code") ? "new" : "old" }),
    );
    open("/events/7");
    expect((await screen.findByLabelText<HTMLInputElement>("招待リンク")).value).toMatch(/\/invite\/old$/);
    await userEvent.click(screen.getByRole("button", { name: "リンクを作り直す" }));
    await userEvent.click(screen.getByRole("button", { name: "作り直す" }));
    await waitFor(() => expect(screen.getByLabelText<HTMLInputElement>("招待リンク").value).toMatch(/\/invite\/new$/));
  });

  it("見られないイベントは「見つかりません」を出す", async () => {
    vi.mocked(api).mockRejectedValue(new ApiError(404, "イベントが見つかりません"));
    open("/events/7");
    expect(await screen.findByRole("heading", { name: "イベントが見つかりません" })).toBeTruthy();
  });
});

describe("参加", () => {
  it("招待リンクから参加すると、コードも送る", async () => {
    vi.mocked(api).mockImplementation(async (_path, options) =>
      event({ inviteOnly: true, joined: options?.method === "POST", participantCount: options ? 4 : 3 }),
    );
    open("/invite/abc");
    expect(await screen.findByText("3 / 10人")).toBeTruthy();
    await userEvent.click(screen.getByRole("button", { name: "参加する" }));
    expect(await screen.findByText("参加予定です")).toBeTruthy();
    expect(api).toHaveBeenCalledWith("/api/events/7/participation", { method: "POST", body: { inviteCode: "abc" } });
    expect(screen.getByText("4 / 10人")).toBeTruthy();
  });

  it("確かめてから取り消し、読み直す", async () => {
    let joined = true;
    vi.mocked(api).mockImplementation(async (_path, options) => {
      if (options?.method === "DELETE") joined = false;
      return event({ joined });
    });
    open("/events/7");
    await userEvent.click(await screen.findByRole("button", { name: "参加を取り消す" }));
    expect(joined).toBe(true);
    await userEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "取り消す" }));
    expect(await screen.findByRole("button", { name: "参加する" })).toBeTruthy();
  });

  it("押す直前に満席になったら、理由を出して満席の表示に変える", async () => {
    let full = false;
    vi.mocked(api).mockImplementation(async (_path, options) => {
      if (options?.method === "POST") {
        full = true;
        throw new ApiError(409, "満席になりました");
      }
      return event({ participantCount: full ? 10 : 9 });
    });
    open("/events/7");
    await userEvent.click(await screen.findByRole("button", { name: "参加する" }));
    expect(await screen.findByRole("button", { name: "キャンセル待ちをする" })).toBeTruthy();
    expect(showError).toHaveBeenCalledWith("満席になりました");
  });

  it("ログインしていない人は、ログインしてこの画面に戻る", async () => {
    me = null;
    vi.mocked(api).mockResolvedValue(event());
    open("/invite/abc");
    const link = await screen.findByRole("link", { name: "ログインして参加する" });
    expect(link.getAttribute("href")).toBe("/login?next=%2Finvite%2Fabc");
  });

  it("主催者には、参加者を見せる", async () => {
    vi.mocked(api).mockImplementation(async (path) =>
      path.endsWith("/participants")
        ? [{ id: "u3", displayName: "ゆい", iconUpdatedAt: null, bio: null }]
        : event({ hosting: true, participantCount: 1 }),
    );
    open("/events/7");
    const list = await screen.findByRole("list", { name: "参加者" });
    expect(await within(list).findByText("ゆい")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "参加する" })).toBeNull();
  });
});

describe("マイページ", () => {
  it("終わったイベントに切り替えられる", async () => {
    vi.mocked(api).mockImplementation(async (path) =>
      path.includes("past=true")
        ? { events: [event({ title: "先月の会", joined: true })], nextCursor: null, total: 1 }
        : { events: [], nextCursor: null, total: 0 },
    );
    open("/me/events");
    expect(await screen.findByText("参加するイベントはまだありません。")).toBeTruthy();
    await userEvent.click(screen.getByLabelText("終わったイベントを見る"));
    expect(await screen.findByRole("link", { name: "先月の会" })).toBeTruthy();
  });
});

describe("投稿と編集", () => {
  it("足りないところを教え、最初の欄に移る", async () => {
    open("/events/new");
    await userEvent.click(screen.getByRole("button", { name: "投稿する" }));
    expect(screen.getByText("タイトルを入力してください")).toBeTruthy();
    expect(screen.getByText("住所か会場名を入力してください")).toBeTruthy();
    expect(document.activeElement).toBe(screen.getByLabelText("タイトル"));
    expect(api).not.toHaveBeenCalled();
  });

  it("日本時間の入力を UTC で送り、詳細へ移る", async () => {
    vi.mocked(api).mockImplementation(async (path) => (path.endsWith("/participants") ? [] : event({ hosting: true })));
    open("/events/new");
    await userEvent.type(screen.getByLabelText("タイトル"), "会議");
    // うるう年の2月29日に当たらないよう、3月2日にする
    const year = new Date().getFullYear() + 1;
    fireEvent.change(screen.getByLabelText("開始"), { target: { value: `${year}-03-02T08:00` } });
    fireEvent.change(screen.getByLabelText("終了"), { target: { value: `${year}-03-02T10:00` } });
    await userEvent.click(screen.getByLabelText("オンラインで開く"));
    await userEvent.type(screen.getByLabelText("参加URL"), "https://meet.example.com/a");
    await userEvent.click(screen.getByLabelText("定員を決めない"));
    await userEvent.type(screen.getByLabelText("説明"), "説明文");
    await userEvent.click(screen.getByRole("button", { name: "投稿する" }));
    expect(vi.mocked(api).mock.calls[0]).toEqual([
      "/api/events",
      {
        method: "POST",
        body: {
          title: "会議", description: "説明文", category: "STUDY", inviteOnly: false, online: true,
          startsAt: `${year}-03-01T23:00:00.000Z`, endsAt: `${year}-03-02T01:00:00.000Z`,
          onlineUrl: "https://meet.example.com/a",
        },
      },
    ]);
    expect(await screen.findByRole("heading", { name: "もくもく会" })).toBeTruthy();
    expect(showToast).toHaveBeenCalledWith("投稿しました");
  });

  it("画像だけ失敗しても、保存できたことを伝えて詳細へ移る", async () => {
    vi.mocked(api).mockImplementation(async (path) => {
      if (path.endsWith("/image")) throw new ApiError(500, "失敗");
      if (path.endsWith("/participants")) return [];
      return event({ hosting: true, imageUrl: "/api/event-images/k" });
    });
    open("/events/7/edit");
    await userEvent.click(await screen.findByRole("button", { name: "画像を外す" }));
    await userEvent.click(screen.getByRole("button", { name: "変更を保存する" }));
    expect(await screen.findByRole("link", { name: "編集する" })).toBeTruthy();
    expect(showToast).toHaveBeenCalledWith(expect.stringContaining("画像は変えられませんでした"));
  });

  it("主催者でない人は編集できない", async () => {
    vi.mocked(api).mockResolvedValue(event());
    open("/events/7/edit");
    expect(await screen.findByText("主催者だけが編集できます。")).toBeTruthy();
  });
});
