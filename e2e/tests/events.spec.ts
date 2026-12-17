import type { Page } from "@playwright/test";
import { expect, newAccount, signUp, test, uniqueText } from "./support";

async function fillEvent(page: Page, title: string) {
  await page.goto("/events/new");
  await page.getByLabel("タイトル").fill(title);
  await page.getByLabel("住所・会場名").fill("渋谷区 青葉ビル 3階");
  await page.getByLabel("説明", { exact: true }).fill("説明の1行目\n2行目");
}

test("画像付きで投稿すると、ログインしていない人も探して見られる", async ({ session }) => {
  const host = await signUp(session, newAccount("host"));
  const title = uniqueText("もくもく会");
  await fillEvent(host, title);
  // 本物の画像として読めるよう、画面の写真を使う
  await host.getByLabel("画像（1枚、なくても投稿できます）").setInputFiles({
    name: "photo.png", mimeType: "image/png", buffer: await host.screenshot(),
  });
  await expect(host.getByAltText("選んだ画像")).toBeVisible();
  await host.getByRole("button", { name: "投稿する" }).click();
  await expect(host.getByRole("heading", { name: title })).toBeVisible();

  const guest = await session();
  await guest.goto("/");
  await guest.getByLabel("キーワード").fill(title);
  await expect(guest.getByText("1件のイベント")).toBeVisible();
  await expect(guest).toHaveURL(/\?q=/);
  await guest.getByRole("link", { name: title }).click();
  await expect(guest.getByRole("heading", { level: 1, name: title })).toBeVisible();
  await expect(guest.getByText("13:00〜15:00")).toBeVisible();
  const cover = guest.locator("img.cover");
  await expect.poll(() => cover.evaluate((img: HTMLImageElement) => img.naturalWidth)).toBeGreaterThan(0);
  await expect(guest.getByRole("link", { name: "編集する" })).toHaveCount(0);

  // 戻っても、探した条件が残っている
  await guest.goBack();
  await expect(guest.getByLabel("キーワード")).toHaveValue(title);
  await expect(guest.getByText("1件のイベント")).toBeVisible();

  // 入力してすぐイベントを開いても、後から動く検索で一覧に引き戻されない
  for (const wait of [0, 150, 250, 290]) {
    await guest.goto("/");
    const link = guest.getByRole("link", { name: title });
    await link.waitFor();
    await guest.getByLabel("キーワード").fill(title);
    await guest.waitForTimeout(wait);
    await link.click();
    await guest.waitForTimeout(600);
    await expect(guest).toHaveURL(/\/events\/\d+$/);
  }
});

test("招待制のイベントは、リンクを開いた人だけが見られ、作り直すと前のリンクは使えない", async ({ session }) => {
  const host = await signUp(session, newAccount("inviter"));
  const title = uniqueText("内輪の会");
  await fillEvent(host, title);
  await host.getByText("招待した人だけ", { exact: false }).first().click();
  await host.getByRole("button", { name: "投稿する" }).click();
  await expect(host.getByRole("heading", { name: title })).toBeVisible();
  const link = host.getByLabel("招待リンク", { exact: true });
  const oldLink = await link.inputValue();

  const guest = await session();
  await guest.goto(host.url());
  await expect(guest.getByRole("heading", { name: "イベントが見つかりません" })).toBeVisible();
  await guest.goto(`/?q=${encodeURIComponent(title)}`);
  await expect(guest.getByText("0件のイベント")).toBeVisible();
  await guest.goto(oldLink);
  await expect(guest.getByRole("heading", { name: title })).toBeVisible();

  await host.getByRole("button", { name: "リンクを作り直す" }).click();
  await host.getByRole("dialog").getByRole("button", { name: "作り直す" }).click();
  await expect(link).not.toHaveValue(oldLink);
  await guest.reload();
  await expect(guest.getByRole("heading", { name: "イベントが見つかりません" })).toBeVisible();
  await guest.goto(await link.inputValue());
  await expect(guest.getByRole("heading", { name: title })).toBeVisible();
});

test("主催者は編集と中止ができる", async ({ session }) => {
  const host = await signUp(session, newAccount("editor"));
  await fillEvent(host, uniqueText("前の名前"));
  await host.getByRole("button", { name: "投稿する" }).click();

  const title = uniqueText("後の名前");
  await host.getByRole("link", { name: "編集する" }).click();
  await host.getByLabel("タイトル").fill(title);
  await host.getByLabel("オンラインで開く").check();
  await host.getByLabel("参加URL").fill("https://meet.example.com/abc");
  await host.getByRole("button", { name: "変更を保存する" }).click();
  await expect(host.getByRole("heading", { name: title })).toBeVisible();
  await expect(host.getByRole("link", { name: "https://meet.example.com/abc" })).toBeVisible();

  const guest = await session();
  await guest.goto(host.url());
  await expect(guest.getByText("参加する人だけに表示します")).toBeVisible();

  await host.getByRole("button", { name: "イベントを中止する" }).click();
  await host.getByRole("dialog").getByRole("button", { name: "中止する" }).click();
  await expect(host.getByText("このイベントは中止になりました。")).toBeVisible();
  await guest.reload();
  await expect(guest.getByText("このイベントは中止になりました。")).toBeVisible();
});
