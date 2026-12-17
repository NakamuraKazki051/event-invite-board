import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { api, ApiError } from "../api";
import type { EventResponse, ReportResponse } from "../api-schema";
import { Participation } from "../components/Participation";
import { UserMenu } from "../components/UserMenu";
import { ReportsPage } from "./ReportsPage";

const showError = vi.fn();
const showToast = vi.fn();
const ME = { id: "u1" };
vi.mock("../api", async (original) => ({ ...(await original<typeof import("../api")>()), api: vi.fn() }));
vi.mock("../auth", () => ({ useAuth: () => ({ me: ME }), useMe: () => ME }));
vi.mock("../feedback", () => ({ useFeedback: () => ({ showError, showToast, clearError: vi.fn() }) }));

const person = (id: string, displayName: string) => ({ id, displayName, iconUpdatedAt: null, bio: null });

beforeEach(() => vi.clearAllMocks());

describe("キャンセル待ち", () => {
  const full = { id: "7", joined: false, capacity: 3, participantCount: 3, waitlistPosition: null } as EventResponse;
  const onChange = vi.fn();
  const reload = vi.fn();
  const show = (event: EventResponse) =>
    render(<Participation event={event} inviteCode="abc" onChange={onChange} reload={reload} />, { wrapper: MemoryRouter });

  it("満席なら待てて、招待コードも送る", async () => {
    const waiting = { ...full, waitlistPosition: 2 };
    vi.mocked(api).mockResolvedValue(waiting);
    show(full);
    expect(screen.queryByRole("button", { name: "参加する" })).toBeNull();
    await userEvent.click(screen.getByRole("button", { name: "キャンセル待ちをする" }));
    expect(api).toHaveBeenCalledWith("/api/events/7/waitlist", { method: "POST", body: { inviteCode: "abc" } });
    expect(onChange).toHaveBeenCalledWith(waiting);
    expect(showToast).toHaveBeenCalledWith("キャンセル待ちに入りました");
  });

  it("押す直前に席が空いたら、読み直す", async () => {
    vi.mocked(api).mockRejectedValue(new ApiError(409, "席が空きました。そのまま参加できます"));
    show(full);
    await userEvent.click(screen.getByRole("button", { name: "キャンセル待ちをする" }));
    expect(showError).toHaveBeenCalledWith("席が空きました。そのまま参加できます");
    expect(reload).toHaveBeenCalled();
  });

  it("順番を見て、やめられる", async () => {
    vi.mocked(api).mockResolvedValue(undefined);
    show({ ...full, waitlistPosition: 2 });
    expect(screen.getByText("キャンセル待ち中です（2番目）")).toBeTruthy();
    await userEvent.click(screen.getByRole("button", { name: "キャンセル待ちをやめる" }));
    expect(api).toHaveBeenCalledWith("/api/events/7/waitlist", { method: "DELETE" });
    expect(reload).toHaveBeenCalled();
  });
});

describe("通報", () => {
  it("理由を選ぶまで送れず、コメントの ID を付けて送る", async () => {
    vi.mocked(api).mockResolvedValue(undefined);
    render(<UserMenu user={person("u2", "けんた")} report={{ eventId: "7", commentId: "5" }} onRestricted={vi.fn()} />);
    await userEvent.click(screen.getByRole("button", { name: "けんたさんへの操作" }));
    await userEvent.click(screen.getByRole("button", { name: "通報する" }));
    const dialog = within(screen.getByRole("dialog", { name: "コメントを通報する" }));
    const send = dialog.getByRole<HTMLButtonElement>("button", { name: "通報する" });
    expect(send.disabled).toBe(true);
    await userEvent.selectOptions(dialog.getByLabelText("理由"), "嫌がらせ");
    await userEvent.click(send);
    expect(api).toHaveBeenCalledWith("/api/reports", {
      method: "POST",
      body: { eventId: 7, commentId: 5, reason: "HARASSMENT", detail: "" },
    });
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
  });

  it("管理者は、非表示にするか問題なしにできる", async () => {
    const report: ReportResponse = {
      id: "1", reason: "SPAM", detail: null, createdAt: "2026-12-17T00:00:00Z", handled: false, hidden: false,
      reporter: person("u3", "みか"), author: person("u2", "けんた"), eventId: "7", eventTitle: "会", commentId: null, body: "説明",
    };
    vi.mocked(api).mockImplementation(async (_path, options) =>
      options ? undefined : { reports: [report, { ...report, id: "2", commentId: "5", hidden: true }], nextCursor: null },
    );
    render(<ReportsPage />, { wrapper: MemoryRouter });
    const [event, comment] = await screen.findAllByRole("listitem");
    await userEvent.click(within(event).getByRole("button", { name: "非表示にする" }));
    expect(api).toHaveBeenCalledWith("/api/admin/events/7/hidden", { method: "PUT" });
    await userEvent.click(within(event).getByRole("button", { name: "問題なしにする" }));
    expect(api).toHaveBeenCalledWith("/api/admin/reports/1/handled", { method: "POST" });
    await userEvent.click(within(comment).getByRole("button", { name: "非表示をやめる" }));
    expect(api).toHaveBeenCalledWith("/api/admin/comments/5/hidden", { method: "DELETE" });
  });
});
