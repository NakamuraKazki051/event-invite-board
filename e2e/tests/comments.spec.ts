import { createEvent, expect, newAccount, signUp, test } from "./support";

test("コメントで質問と回答ができ、ブロックすると参加もコメントもできなくなる", async ({ session }) => {
  const host = await signUp(session, newAccount("host"));
  const account = newAccount("guest");
  const guest = await signUp(session, account);
  const event = await createEvent(host, { inviteOnly: true, capacity: 5 });

  await guest.goto(`/invite/${event.inviteCode}`);
  await guest.getByRole("button", { name: "参加する", exact: true }).click();
  await guest.getByLabel("コメントを書く").fill("途中からでも大丈夫ですか？");
  await guest.getByRole("button", { name: "コメントする" }).click();

  await host.goto(`/events/${event.id}`);
  const comments = host.getByRole("list", { name: "コメント" });
  await expect(comments.getByText("途中からでも大丈夫ですか？")).toBeVisible();
  await host.getByLabel("コメントを書く").fill("大丈夫です");
  await host.getByRole("button", { name: "コメントする" }).click();
  await guest.reload();
  await expect(guest.getByRole("listitem").filter({ hasText: "大丈夫です" }).getByText("主催者", { exact: true })).toBeVisible();

  await comments.getByRole("button", { name: `${account.displayName}さんへの操作` }).click();
  await host.screenshot({ path: "test-results/comments.png", fullPage: true });
  await host.getByRole("button", { name: "ブロックする" }).click();
  await host.getByRole("dialog").getByRole("button", { name: "ブロックする" }).click();
  await expect(comments.getByText("途中からでも大丈夫ですか？")).toHaveCount(0);

  await guest.reload();
  await guest.getByRole("button", { name: "参加する", exact: true }).click();
  await expect(guest.getByRole("alert")).toContainText("このイベントには、参加やコメントができません");

  await host.goto("/settings");
  await host.getByRole("button", { name: `${account.displayName}さんのブロックを解除` }).click();
  await expect(host.getByText(/ブロックを解除しました/)).toBeVisible();
  await guest.reload();
  await guest.getByRole("button", { name: "参加する", exact: true }).click();
  await expect(guest.getByText("参加予定です")).toBeVisible();
});
