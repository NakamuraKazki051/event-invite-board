import { createEvent, expect, newAccount, signUp, test } from "./support";

test("満席のイベントでキャンセル待ちをすると、空いた席に申し込んだ順で入れる", async ({ session }) => {
  const host = await signUp(session, newAccount("host"));
  const first = await signUp(session, newAccount("ann"));
  const second = await signUp(session, newAccount("ben"));
  const third = await signUp(session, newAccount("cat"));
  const late = await signUp(session, newAccount("dan"));
  const event = await createEvent(host);
  const join = (page: typeof host, id = event.id) => page.request.post(`/api/events/${id}/participation`, { data: {} });
  const wait = (page: typeof host, id = event.id) => page.request.post(`/api/events/${id}/waitlist`, { data: {} });

  await join(first);
  await second.goto(`/events/${event.id}`);
  await second.getByRole("button", { name: "キャンセル待ちをする" }).click();
  await expect(second.getByText("キャンセル待ち中です（1番目）")).toBeVisible();
  await second.screenshot({ path: "test-results/waitlist.png" });

  await first.goto(`/events/${event.id}`);
  await first.getByRole("button", { name: "参加を取り消す" }).click();
  await first.getByRole("button", { name: "取り消す", exact: true }).click();
  await expect(first.getByRole("button", { name: "キャンセル待ちをする" })).toBeVisible();
  await second.goto("/");
  await second.getByRole("link", { name: "通知 1" }).click();
  await expect(second.getByText("席が空いたので、キャンセル待ちから参加になりました")).toBeVisible();

  // 取り消しと同時に別の人が申し込んでも、席は待っていた人に渡り、定員を超えない
  for (let round = 0; round < 8; round++) {
    const { id } = await createEvent(host);
    await join(first, id);
    await wait(second, id);
    const [, ...others] = await Promise.all([
      first.request.delete(`/api/events/${id}/participation`),
      join(late, id),
      wait(third, id),
    ]);
    expect(others[0].status()).toBe(409);
    expect(others[1].status()).toBe(200);
    const seen = await (await second.request.get(`/api/events/${id}`)).json();
    expect([seen.joined, seen.participantCount, seen.waitlistCount]).toEqual([true, 1, 1]);
  }
});

test("通報されたイベントを管理者が非表示にすると、ほかの人には見えなくなる", async ({ session }) => {
  // アプリの起動時に ADMIN_EMAILS で決めてある管理者
  const admin = await signUp(session, { ...newAccount("admin"), email: "admin@example.com" });
  const host = await signUp(session, newAccount("host"));
  const guest = await signUp(session, newAccount("guest"));
  const event = await createEvent(host);

  await guest.goto(`/events/${event.id}`);
  await guest.getByRole("button", { name: /さんへの操作/ }).click();
  await guest.getByRole("button", { name: "通報する" }).click();
  const dialog = guest.getByRole("dialog");
  await dialog.getByLabel("理由").selectOption("宣伝・詐欺");
  await guest.screenshot({ path: "test-results/report-dialog.png" });
  await dialog.getByRole("button", { name: "通報する" }).click();
  await expect(guest.getByText("通報しました。運営が確認します")).toBeVisible();
  await expect(guest.getByRole("link", { name: /^通報/ })).toHaveCount(0);

  await admin.goto("/");
  await admin.getByRole("link", { name: "通報 1" }).click();
  await expect(admin.getByRole("link", { name: event.title })).toBeVisible();
  await admin.screenshot({ path: "test-results/reports.png" });
  await admin.getByRole("button", { name: "非表示にする" }).click();
  await expect(admin.getByText("対応が必要な通報はありません。")).toBeVisible();

  await guest.reload();
  await expect(guest.getByText(/見つかりません/)).toBeVisible();
  await host.goto(`/events/${event.id}`);
  await expect(host.getByText("運営が非表示にしています。ほかの人には見えません。")).toBeVisible();
});
