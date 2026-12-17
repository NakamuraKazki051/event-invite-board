import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { api, ApiError } from "../api";
import type { EventResponse } from "../api-schema";
import { EditEventPage, NewEventPage } from "./EventFormPage";
import { EventPage } from "./EventPage";
import { HomePage } from "./HomePage";

const showError = vi.fn();
const showToast = vi.fn();
const me = { id: "u1", displayName: "アリス" };
vi.mock("../api", async (original) => ({ ...(await original<typeof import("../api")>()), api: vi.fn() }));
vi.mock("../auth", () => ({ useAuth: () => ({ me, loading: false }), useMe: () => me }));
vi.mock("../feedback", () => ({ useFeedback: () => ({ showError, showToast, clearError: vi.fn() }) }));

const later = (days: number, hours = 0) => new Date(Date.now() + days * 86400_000 + hours * 3600_000).toISOString();

function event(over: Partial<EventResponse> = {}): EventResponse {
  return {
    id: "7", title: "もくもく会", description: "説明です", category: "STUDY", startsAt: later(3), endsAt: later(3, 2),
    online: false, prefecture: "東京都", place: "青葉ビル", onlineUrl: null, capacity: 10, inviteOnly: false,
    inviteCode: null, cancelled: false, hosting: false, imageUrl: null,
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
        <Route path="invite/:code" element={<EventPage />} />
      </Routes>
    </MemoryRouter>,
  );
}

beforeEach(() => {
  vi.clearAllMocks();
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
    expect(screen.getByText("参加する人だけに表示します")).toBeTruthy();
    expect(screen.queryByRole("link", { name: "編集する" })).toBeNull();
    expect(screen.queryByLabelText("招待リンク")).toBeNull();
  });

  it("主催者は、確かめてから中止できる", async () => {
    vi.mocked(api).mockImplementation(async (path) => event({ hosting: true, cancelled: path.endsWith("/cancel") }));
    open("/events/7");
    await userEvent.click(await screen.findByRole("button", { name: "イベントを中止する" }));
    expect(api).toHaveBeenCalledTimes(1);
    await userEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "中止する" }));
    expect(await screen.findByText("このイベントは中止になりました。")).toBeTruthy();
    expect(screen.queryByRole("link", { name: "編集する" })).toBeNull();
  });

  it("主催者は、招待リンクを作り直せる", async () => {
    vi.mocked(api).mockImplementation(async (path) =>
      event({ hosting: true, inviteOnly: true, inviteCode: path.endsWith("/invite-code") ? "new" : "old" }),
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
    vi.mocked(api).mockResolvedValue(event({ hosting: true }));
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
