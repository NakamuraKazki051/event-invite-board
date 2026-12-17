import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { api } from "../api";
import type { EventResponse, EventSummary, NotificationResponse } from "../api-schema";
import { EventTools } from "../components/EventTools";
import { monthDays, shiftMonth } from "../events";
import { CalendarPage } from "./CalendarPage";
import { NotificationsPage } from "./NotificationsPage";

const ME = { id: "u1" };
let me: typeof ME | null = ME;
vi.mock("../api", async (original) => ({ ...(await original<typeof import("../api")>()), api: vi.fn() }));
vi.mock("../auth", () => ({ useAuth: () => ({ me }), useMe: () => ME }));
vi.mock("../feedback", () => ({ useFeedback: () => ({ showError: vi.fn(), showToast: vi.fn() }) }));

beforeEach(() => {
  vi.clearAllMocks();
  me = ME;
});

describe("通知", () => {
  it("一覧を出し、出した分だけ読んだことにする", async () => {
    const base = { eventId: "7", eventTitle: "会", actorName: null, createdAt: new Date().toISOString() };
    const items: NotificationResponse[] = [
      { ...base, id: "12", kind: "COMMENTED", actorName: "けんた", read: false },
      { ...base, id: "11", kind: "EVENT_CANCELLED", read: true },
    ];
    vi.mocked(api).mockImplementation(async (_path, options) =>
      options ? undefined : { notifications: items, nextCursor: null },
    );
    render(<NotificationsPage />, { wrapper: MemoryRouter });
    const [first, second] = await screen.findAllByRole("listitem");
    expect(first.textContent).toContain("けんたさんがコメントしました");
    expect(within(first).getByText("新着")).toBeTruthy();
    expect(within(second).queryByText("新着")).toBeNull();
    expect(within(second).getByRole("link").getAttribute("href")).toBe("/events/7");
    await waitFor(() =>
      expect(api).toHaveBeenCalledWith("/api/me/notifications/read", { method: "POST", body: { upTo: 12 } }),
    );
  });
});

describe("カレンダー", () => {
  it("月の日数と、1日の曜日を正しく並べる", () => {
    expect(monthDays("2026-12")).toMatchObject({ blanks: 2 });
    expect(monthDays("2026-12").days).toHaveLength(31);
    expect(monthDays("2028-02").days.at(-1)).toBe("2028-02-29");
    expect(shiftMonth("2026-12", 1)).toBe("2027-01");
    expect(shiftMonth("2027-01", -1)).toBe("2026-12");
  });

  it("日を選ぶとその日だけになり、月を移ると読み直す", async () => {
    const event = (id: string, title: string, startsAt: string) =>
      ({ id, title, startsAt, endsAt: startsAt, category: "MUSIC", online: true, capacity: null }) as EventSummary;
    vi.mocked(api).mockImplementation(async (path) =>
      path.includes("2027-01")
        ? // 日本時間では 1/5 の 0:00
          [event("1", "初詣", "2027-01-04T15:00:00Z"), event("2", "新年会", "2027-01-09T03:00:00Z")]
        : [],
    );
    render(
      <MemoryRouter initialEntries={["/calendar?month=2027-01"]}>
        <CalendarPage />
      </MemoryRouter>,
    );
    await userEvent.click(await screen.findByRole("button", { name: "1月5日 1件" }));
    expect(screen.getByRole("link", { name: "初詣" })).toBeTruthy();
    expect(screen.queryByRole("link", { name: "新年会" })).toBeNull();
    await userEvent.click(screen.getByRole("button", { name: "次の月" }));
    expect(await screen.findByText("イベントはありません。")).toBeTruthy();
    expect(api).toHaveBeenLastCalledWith("/api/calendar?month=2027-02&mine=false");
    await userEvent.click(screen.getByLabelText("参加・主催するものだけ"));
    await waitFor(() => expect(api).toHaveBeenLastCalledWith("/api/calendar?month=2027-02&mine=true"));
  });
});

describe("気になる", () => {
  const event = { id: "7", bookmarked: false, endsAt: new Date(Date.now() + 1e7).toISOString() } as EventResponse;

  it("入れて、外せる", async () => {
    vi.mocked(api).mockResolvedValue(undefined);
    const onChange = vi.fn();
    const { rerender } = render(<EventTools event={event} inviteCode={undefined} onChange={onChange} />);
    await userEvent.click(screen.getByRole("button", { name: "☆ 気になる" }));
    expect(api).toHaveBeenLastCalledWith("/api/events/7/bookmark", { method: "PUT" });
    expect(onChange).toHaveBeenCalledWith({ ...event, bookmarked: true });
    rerender(<EventTools event={{ ...event, bookmarked: true }} inviteCode={undefined} onChange={onChange} />);
    await userEvent.click(screen.getByRole("button", { pressed: true }));
    expect(api).toHaveBeenLastCalledWith("/api/events/7/bookmark", { method: "DELETE" });
  });

  it("招待制のイベントと、ログインしていない人には出さない", () => {
    const { rerender } = render(<EventTools event={{ ...event, inviteOnly: true }} inviteCode="c" onChange={vi.fn()} />);
    expect(screen.queryByRole("button", { name: /気になる/ })).toBeNull();
    me = null;
    rerender(<EventTools event={event} inviteCode={undefined} onChange={vi.fn()} />);
    expect(screen.queryByRole("button", { name: /気になる/ })).toBeNull();
    expect(screen.getByRole("button", { name: "カレンダーに追加" })).toBeTruthy();
  });
});
