import { readFile } from "node:fs/promises";
import { createEvent, expect, newAccount, signUp, test } from "./support";

test("気になるに入れたイベントに参加し、カレンダーで見て、変更の通知を受け取れる", async ({ session }) => {
  const host = await signUp(session, newAccount("host"));
  const account = newAccount("guest");
  const guest = await signUp(session, account);
  const event = await createEvent(host, { capacity: 5 });

  await guest.goto(`/events/${event.id}`);
  await guest.getByRole("button", { name: "☆ 気になる" }).click();
  await expect(guest.getByRole("button", { name: "★ 気になるに入れています" })).toBeVisible();
  await guest.goto("/me/events/bookmarks");
  await guest.getByRole("link", { name: event.title }).click();
  await guest.getByRole("button", { name: "参加する", exact: true }).click();
  await expect(guest.getByText("参加予定です")).toBeVisible();

  // 参加しているので、参加URLも入る
  const downloading = guest.waitForEvent("download");
  await guest.getByRole("button", { name: "カレンダーに追加" }).click();
  const file = (await readFile(await (await downloading).path(), "utf8")).replaceAll("\r\n ", "");
  expect(file).toContain(`SUMMARY:${event.title}`);
  expect(file).toContain("https://meet.example.com/abc");

  const start = new Date(Date.now() + 3 * 86400_000 + 9 * 3600_000);
  await guest.goto(`/calendar?month=${start.toISOString().slice(0, 7)}&mine=true`);
  await guest.getByRole("button", { name: `${start.getUTCMonth() + 1}月${start.getUTCDate()}日 1件` }).click();
  await expect(guest.getByRole("link", { name: event.title })).toBeVisible();
  await guest.screenshot({ path: "test-results/calendar.png", fullPage: true });
  await guest.setViewportSize({ width: 390, height: 800 });
  await guest.screenshot({ path: "test-results/calendar-phone.png", fullPage: true });

  // 主催者には参加の通知。見たら数が消える
  await host.goto("/");
  await host.getByRole("link", { name: "通知 1" }).click();
  await expect(host.getByText(`${account.displayName}さんが参加を申し込みました`)).toBeVisible();
  await host.screenshot({ path: "test-results/notifications.png" });
  await expect(host.getByRole("link", { name: "通知", exact: true })).toBeVisible();

  await host.goto(`/events/${event.id}`);
  await host.getByRole("button", { name: "イベントを中止する" }).click();
  await host.getByRole("button", { name: "中止する", exact: true }).click();
  await expect(host.getByText("このイベントは中止になりました。")).toBeVisible();
  await guest.goto("/notifications");
  await expect(guest.getByText("申し込んだイベントが中止になりました")).toBeVisible();
  const overflow = await guest.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);
  expect(overflow).toBeLessThanOrEqual(0);
});
