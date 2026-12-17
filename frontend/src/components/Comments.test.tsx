import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { api, ApiError } from "../api";
import type { CommentResponse, EventResponse } from "../api-schema";
import { RestrictionSettings } from "../pages/RestrictionSettings";
import { Comments } from "./Comments";

const showError = vi.fn();
const ME = { id: "u1", displayName: "アリス" };
let me: typeof ME | null = ME;
vi.mock("../api", async (original) => ({ ...(await original<typeof import("../api")>()), api: vi.fn() }));
vi.mock("../auth", () => ({ useAuth: () => ({ me }) }));
vi.mock("../feedback", () => ({ useFeedback: () => ({ showError, showToast: vi.fn() }) }));

const person = (id: string, displayName: string) => ({ id, displayName, iconUpdatedAt: null, bio: null });
const comment = (id: string, body: string, over: Partial<CommentResponse> = {}): CommentResponse => ({
  id, body, createdAt: new Date().toISOString(), user: person("u2", "けんた"), mine: false, byHost: false, ...over,
});
const show = (inviteCode?: string) =>
  render(
    <MemoryRouter>
      <Comments event={{ id: "7" } as EventResponse} inviteCode={inviteCode} />
    </MemoryRouter>,
  );
const bodies = () => screen.getAllByRole("listitem").map((li) => li.querySelector("p")!.textContent);

beforeEach(() => {
  vi.clearAllMocks();
  me = ME;
});

describe("コメント", () => {
  it("古い順に並べ、前のコメントを上に足す", async () => {
    vi.mocked(api).mockImplementation(async (path) =>
      path.includes("cursor=2")
        ? { comments: [comment("1", "一")], nextCursor: null }
        : { comments: [comment("3", "三"), comment("2", "二")], nextCursor: "2" },
    );
    show("abc");
    await userEvent.click(await screen.findByRole("button", { name: "前のコメントを見る" }));
    expect(bodies()).toEqual(["一", "二", "三"]);
    expect(api).toHaveBeenCalledWith("/api/events/7/comments?inviteCode=abc&cursor=2");
    expect(screen.queryByRole("button", { name: "前のコメントを見る" })).toBeNull();
  });

  it("書くと最後に足し、失敗したら書いた文を残す", async () => {
    let fail = true;
    vi.mocked(api).mockImplementation(async (_path, options) => {
      if (!options) return { comments: [], nextCursor: null };
      if (fail) throw new ApiError(429, "多すぎます");
      return comment("9", "質問です", { mine: true, user: person("u1", "アリス") });
    });
    show();
    const box = await screen.findByLabelText<HTMLTextAreaElement>("コメントを書く");
    await userEvent.type(box, "質問です");
    expect(screen.getByText("あと496字")).toBeTruthy();
    await userEvent.click(screen.getByRole("button", { name: "コメントする" }));
    expect(showError).toHaveBeenCalledWith("多すぎます");
    expect(box.value).toBe("質問です");
    fail = false;
    await userEvent.click(screen.getByRole("button", { name: "コメントする" }));
    expect(bodies()).toEqual(["質問です"]);
    expect(box.value).toBe("");
  });

  it("削除は自分のコメント、ブロックとミュートはほかの人のコメントにだけ出す", async () => {
    vi.mocked(api).mockImplementation(async (_path, options) =>
      options
        ? undefined
        : { comments: [comment("2", "自分", { mine: true, user: person("u1", "アリス") }), comment("1", "他人")], nextCursor: null },
    );
    show();
    const [other, mine] = await screen.findAllByRole("listitem");
    expect(within(other).queryByRole("button", { name: "削除" })).toBeNull();
    expect(within(mine).queryByRole("button", { name: /への操作/ })).toBeNull();

    await userEvent.click(within(other).getByRole("button", { name: "けんたさんへの操作" }));
    await userEvent.click(screen.getByRole("button", { name: "ブロックする" }));
    expect(api).toHaveBeenCalledTimes(1);
    await userEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "ブロックする" }));
    expect(api).toHaveBeenCalledWith("/api/me/restrictions/BLOCK/u2", { method: "PUT" });

    await userEvent.click(screen.getByRole("button", { name: "削除" }));
    await userEvent.click(screen.getByRole("button", { name: "削除する" }));
    expect(api).toHaveBeenCalledWith("/api/comments/2", { method: "DELETE" });
  });

  it("ログインしていない人は、読むだけ", async () => {
    me = null;
    vi.mocked(api).mockResolvedValue({ comments: [comment("1", "一")], nextCursor: null });
    show();
    expect(await screen.findByRole("link", { name: "ログイン" })).toBeTruthy();
    expect(screen.queryByLabelText("コメントを書く")).toBeNull();
    expect(screen.queryByRole("button", { name: /への操作/ })).toBeNull();
  });
});

describe("ブロックとミュートの設定", () => {
  it("解除すると一覧から消える", async () => {
    vi.mocked(api).mockImplementation(async (_path, options) =>
      options ? undefined : { blocked: [person("u2", "けんた")], muted: [person("u2", "けんた")] },
    );
    render(<RestrictionSettings />);
    await userEvent.click(await screen.findByRole("button", { name: "けんたさんのミュートを解除" }));
    expect(api).toHaveBeenCalledWith("/api/me/restrictions/MUTE/u2", { method: "DELETE" });
    expect(screen.queryByRole("list", { name: "ミュートしている人" })).toBeNull();
    expect(screen.getByRole("list", { name: "ブロックしている人" })).toBeTruthy();
  });
});
