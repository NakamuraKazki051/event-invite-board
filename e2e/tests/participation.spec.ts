import type { Page } from "@playwright/test";
import { expect, newAccount, signUp, test, uniqueText } from "./support";

/** イベントを API で作る */
async function createEvent(host: Page, over: Record<string, unknown> = {}) {
  const start = Date.now() + 3 * 86400_000;
  const title = uniqueText("参加の会");
  const response = await host.request.post("/api/events", {
    data: {
      title, description: "説明", category: "LOCAL", startsAt: new Date(start).toISOString(),
      endsAt: new Date(start + 7200_000).toISOString(), online: true, onlineUrl: "https://meet.example.com/abc",
      capacity: 1, inviteOnly: false, ...over,
    },
  });
  expect(response.status()).toBe(201);
  return (await response.json()) as { id: string; title: string; inviteCode: string };
}

test("招待リンクからログインして参加し、マイページから取り消せる", async ({ session }) => {
  const host = await signUp(session, newAccount("host"));
  const event = await createEvent(host, { inviteOnly: true });
  const account = newAccount("guest");
  await signUp(session, account);

  const page = await session();
  await page.goto(`/invite/${event.inviteCode}`);
  await expect(page.getByText("参加すると表示されます")).toBeVisible();
  await page.getByRole("link", { name: "ログインして参加する" }).click();
  await page.locator("input[name=email]").fill(account.email);
  await page.locator("input[name=password]").fill(account.password);
  await page.getByRole("button", { name: "ログインする", exact: true }).click();
  await page.getByRole("button", { name: "参加する", exact: true }).click();
  await expect(page.getByText("参加予定です")).toBeVisible();
  await expect(page.getByRole("link", { name: "https://meet.example.com/abc" })).toBeVisible();

  await host.goto(`/events/${event.id}`);
  await expect(host.getByRole("list", { name: "参加者" }).getByText(account.displayName)).toBeVisible();

  await page.getByRole("link", { name: "マイページ" }).click();
  await page.getByRole("link", { name: event.title }).click();
  await page.getByRole("button", { name: "参加を取り消す" }).click();
  await page.getByRole("dialog").getByRole("button", { name: "取り消す" }).click();
  // 招待制なので、取り消すとリンク無しでは見られなくなる
  await expect(page.getByRole("heading", { name: "イベントが見つかりません" })).toBeVisible();
  await host.reload();
  await expect(host.getByText("まだ参加者はいません。")).toBeVisible();
});

test("残り1席に同時に申し込んでも、参加できるのは1人だけ", async ({ session }) => {
  const host = await signUp(session, newAccount("host"));
  const people = [];
  for (const name of ["ann", "ben", "cat", "dan"]) people.push(await signUp(session, newAccount(name)));

  let last = "";
  for (let round = 0; round < 10; round++) {
    const { id } = await createEvent(host);
    const responses = await Promise.all(
      people.map((page) => page.request.post(`/api/events/${id}/participation`, { data: {} })),
    );
    expect(responses.map((r) => r.status()).sort()).toEqual([200, 409, 409, 409]);
    const event = await (await host.request.get(`/api/events/${id}`)).json();
    expect(event.participantCount).toBe(1);
    last = id;
  }
  const guest = await session();
  await guest.goto(`/events/${last}`);
  await expect(guest.getByRole("button", { name: "満席です" })).toBeVisible();
});
