import { render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router";
import { afterEach, describe, expect, it, vi } from "vitest";
import { App } from "../App";
import { AuthProvider } from "../auth";
import { FeedbackProvider } from "../feedback";

const ME = { id: "u1", email: "a@example.com", displayName: "アリス", iconUpdatedAt: null, bio: null, createdAt: "2026-12-17T00:00:00Z" };

function renderApp(path: string, me: typeof ME | null) {
  vi.stubGlobal(
    "fetch",
    vi.fn(async (path: string) =>
      path.startsWith("/api/events")
        ? new Response(JSON.stringify({ events: [], nextCursor: null, total: 0 }))
        : new Response(JSON.stringify(me ?? { message: "ログインしていません" }), { status: me ? 200 : 401 }),
    ),
  );
  render(
    <MemoryRouter initialEntries={[path]}>
      <AuthProvider>
        <FeedbackProvider>
          <App />
        </FeedbackProvider>
      </AuthProvider>
    </MemoryRouter>,
  );
}

afterEach(() => vi.unstubAllGlobals());

describe("画面の共通部分", () => {
  it("ログインしていない人も、トップを開ける", async () => {
    renderApp("/", null);
    expect(await screen.findByRole("link", { name: "新規登録" })).toBeTruthy();
    expect(screen.getByRole("heading", { name: "これからのイベント" })).toBeTruthy();
    expect(screen.queryByRole("button", { name: "ログアウト" })).toBeNull();
  });

  it("ログイン中は、設定とログアウトを出す", async () => {
    renderApp("/", ME);
    expect(await screen.findByRole("button", { name: "ログアウト" })).toBeTruthy();
    expect(screen.getByRole("link", { name: "設定" })).toBeTruthy();
    expect(screen.getByRole("link", { name: "投稿する" })).toBeTruthy();
    expect(screen.getByRole("link", { name: "マイページ" })).toBeTruthy();
  });

  it("知らない URL は「見つかりません」を出す", async () => {
    renderApp("/no-such-page", null);
    expect(await screen.findByRole("heading", { name: "ページが見つかりません" })).toBeTruthy();
  });
});
