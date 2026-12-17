import { describe, expect, it } from "vitest";
import type { EventSummary } from "./api-schema";
import { fromInput, groupByDay, japanDate, timeRange, toInput } from "./events";

describe("イベントの日時", () => {
  it("端末の設定によらず日本時間で出す", () => {
    expect(japanDate("2026-12-19T15:30:00Z")).toEqual({ day: "2026-12-20", shortDay: "12/20", weekday: "日", time: "00:30" });
  });

  it("入力欄の日本時間と UTC を行き来できる", () => {
    expect(fromInput("2027-01-01T08:00")).toBe("2026-12-31T23:00:00.000Z");
    expect(toInput("2026-12-31T23:00:00Z")).toBe("2027-01-01T08:00");
  });

  it("日をまたぐときだけ、終わりの日付を出す", () => {
    expect(timeRange({ startsAt: "2026-12-20T04:00:00Z", endsAt: "2026-12-20T06:00:00Z" })).toBe("13:00〜15:00");
    expect(timeRange({ startsAt: "2026-12-20T13:00:00Z", endsAt: "2026-12-20T20:00:00Z" })).toBe("22:00〜12月21日（月）05:00");
  });

  it("日本の日付ごとにまとめる", () => {
    const event = (id: string, startsAt: string) => ({ id, startsAt }) as EventSummary;
    const days = groupByDay([
      event("1", "2026-12-19T14:59:00Z"),
      event("2", "2026-12-19T15:00:00Z"),
      event("3", "2026-12-20T05:00:00Z"),
    ]);
    expect(days.map((d) => [d.day, d.items.map((e) => e.id)])).toEqual([
      ["2026-12-19", ["1"]],
      ["2026-12-20", ["2", "3"]],
    ]);
  });
});
