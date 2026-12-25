# API の説明

イベント招待掲示板の API を使う・直すときに、先に知っておきたいことをまとめています。項目ごとの細かい形は、コードから作る仕様書 [openapi.yaml](./openapi.yaml) にあります。食い違っていたら、仕様書のほうが正しいです。

## 仕様書を画面で見る

アプリを手元で起動して（[動かし方](../README.md#動かし方)）、http://localhost:8080/swagger-ui.html を開きます。ログインの API を試すと Cookie が付くので、そのままほかの API も試せます。AWS では `API_DOCS_ENABLED=false` で切っています。

## 基本

| 項目 | 内容 |
| --- | --- |
| URL | 手元は `http://localhost:8080/api/...`、AWS は `https://xxxx.cloudfront.net/api/...` |
| 形式 | JSON。画像を送るときだけ `multipart/form-data` |
| ログインの証明 | Cookie（`HttpOnly` なので JavaScript からは読めない） |
| 日時 | UTC（例：`2026-12-25T01:00:00Z`）。画面が日本時間に直す |
| ID | 応答では文字列 |

## ログイン

```mermaid
sequenceDiagram
    participant B as ブラウザ
    participant A as API
    B->>A: POST /api/auth/register
    A-->>B: 201（確認メールは応答のあとに送る）
    B->>A: POST /api/auth/verify-email（メールのリンクのトークン）
    A-->>B: 204
    B->>A: POST /api/auth/login
    A-->>B: 200 + Cookie 2つ
    B->>A: ログインが要る API（Cookie は自動で付く）
    A-->>B: 応答 + X-Access-Token-Expires-In
    B->>A: POST /api/auth/refresh（切れる少し前）
    A-->>B: 204 + 新しい Cookie 2つ
```

| Cookie | 中身 | 期限 | 送られる先 | SameSite |
| --- | --- | --- | --- | --- |
| `EVENT_TOKEN` | アクセストークン（JWT、HS256） | 15分 | すべて | Lax |
| `EVENT_REFRESH` | リフレッシュトークン | 7日（使うたびに延びる） | `/api/auth` だけ | Strict |

- AWS では、どちらの Cookie にも `Secure` が付きます。
- リフレッシュトークンは、使うたびに新しいものに替わります。使い終わったものが30秒以上たってまた届いたら、盗まれたとみなして、そのログインを終えます。
- JWT は期限前でも無効にできます。毎回 DB を見て、ログアウトしたログインと、パスワードを変える前のログインを断ります。
- 2段階認証が有効な人が `code` なしでログインすると、401 と `"code": "TWO_FACTOR_REQUIRED"` が返ります。認証アプリの6桁かリカバリーコードを `code` に入れて、もう一度送ります。
- 確認メールのリンクは24時間、パスワード再設定のリンクは1時間有効です。

## エラー

どの API も、アプリが返すエラーは同じ形です。`message` は画面にそのまま出せます。

```json
{
  "timestamp": "2026-12-25T01:00:00Z",
  "status": 409,
  "message": "満席になりました"
}
```

| ステータス | 主な意味 |
| --- | --- |
| 400 | 入力が正しくない |
| 401 | ログインしていない、期限切れ、メールアドレスかパスワードが違う |
| 403 | メールアドレスの確認がまだ、主催者ではない、主催者にブロックされている、許可していないサイトからの呼び出し |
| 404 | 見つからない。**見せてはいけないものも 404**（招待制のイベントや、管理者の API があることを知らせない） |
| 409 | 今の状態ではできない（満席、中止・終了したイベント、登録済みのメールアドレスなど） |
| 413 | ファイルが大きすぎる |
| 429 | 回数が多すぎる |
| 500 | サーバーのエラー |

許可していないサイトからの呼び出しと、AWS で CloudFront を通らなかったリクエストの 403 は、アプリの処理に入る前に断るので、この形ではありません。

## 応答のヘッダー

| ヘッダー | 内容 |
| --- | --- |
| `X-Request-Id` | リクエストごとの ID。アプリのログにも同じ値が出るので、問題を調べるときに使う |
| `X-Access-Token-Expires-In` | アクセストークンの残り秒数。画面はこれを見て、切れる前に作り直す |

## 回数の制限

超えると 429 が返ります。回数はアプリのメモリに置くので、再起動すると数え直しになります。

| 操作 | 上限 | 数える単位 |
| --- | --- | --- |
| ログイン | 5分に10回 | メールアドレス |
| 登録 | 1時間に5回（※） | IP |
| 確認メールの再送 | 1時間に3回。IP でも1時間に5回（※） | メールアドレスと IP |
| パスワード再設定のメール | 1時間に3回。IP でも制限（※） | メールアドレスと IP |
| メールアドレスの変更 | 1時間に3回 | ユーザー |
| 2段階認証のコード | 5分に10回 | ユーザー |
| アカウントの削除 | 5分に5回 | ユーザー |
| イベントの投稿 | 1時間に20回 | ユーザー |
| コメント | 5分に20回 | ユーザー |
| 通報 | 1時間に20回 | ユーザー |

※ IP の上限は環境変数 `REGISTER_PER_HOUR` の値です。AWS では5、手元では実質なし（100000）です。

## 続きの読み込み

一覧の応答に `nextCursor` が入ります。続きを読むときは、それを `cursor` に付けて同じ API を呼びます。`null` なら続きはありません。値の中身は変わることがあるので、画面側で組み立てないでください。

```
GET /api/events?category=MUSIC
GET /api/events?category=MUSIC&cursor=（前の応答の nextCursor）
```

1回の件数は、イベントが20件、コメント・通知・通報が30件です。

## 招待制のイベント

招待制のイベントを見られるのは、次の人だけです。ほかの人には 404 を返します。

- 主催者
- 参加している人と、キャンセル待ちの人
- 正しい招待コードを持つ人（ログインしていなくてもよい）
- 管理者（通報されたものと、非表示にしたものだけ）

招待コードの渡し方は、API によって違います。

| 操作 | 渡し方 |
| --- | --- |
| 詳細を見る | `GET /api/invites/{code}` |
| コメントを読む、`.ics` を取る | `?inviteCode=...` |
| 参加、キャンセル待ち | 本文の `{"inviteCode": "..."}` |

オンラインの参加 URL（`onlineUrl`）は、主催者と参加している人にだけ返します。ほかの人には `null` です。

## API の一覧

「要」はログインが要るもの、「管理者」は管理者だけが使えるものです。

### 認証

| メソッド | パス | 内容 | ログイン |
| --- | --- | --- | --- |
| POST | `/api/auth/register` | ユーザー登録 | — |
| POST | `/api/auth/verify-email` | メールアドレスの確認 | — |
| POST | `/api/auth/resend-verification` | 確認メールの再送 | — |
| POST | `/api/auth/login` | ログイン | — |
| POST | `/api/auth/refresh` | アクセストークンを作り直す | —（`EVENT_REFRESH` が要る） |
| POST | `/api/auth/logout` | この端末からログアウト | — |
| GET | `/api/auth/me` | ログイン中の自分の情報 | 要 |
| POST | `/api/auth/forgot-password` | パスワード再設定のメールを送る | — |
| POST | `/api/auth/reset-password` | 新しいパスワードを決める | — |

### イベント

| メソッド | パス | 内容 | ログイン |
| --- | --- | --- | --- |
| GET | `/api/events` | 公開イベントの一覧・検索 | — |
| POST | `/api/events` | 投稿 | 要 |
| GET | `/api/events/{id}` | 詳細 | — |
| PUT | `/api/events/{id}` | 編集 | 要（主催者） |
| DELETE | `/api/events/{id}` | 削除（参加する人がいなければ） | 要（主催者） |
| POST | `/api/events/{id}/cancel` | 中止 | 要（主催者） |
| PUT | `/api/events/{id}/image` | 画像を付ける・変える（項目名は `image`） | 要（主催者） |
| DELETE | `/api/events/{id}/image` | 画像を外す | 要（主催者） |
| GET | `/api/event-images/{key}` | 画像 | — |
| POST | `/api/events/{id}/invite-code` | 招待リンクを作り直す | 要（主催者） |
| GET | `/api/invites/{code}` | 招待リンクから見る詳細 | — |
| GET | `/api/calendar` | 1か月のイベント（`month=2026-12`） | — |
| GET | `/api/events/{id}/calendar.ics` | カレンダーアプリ用のファイル | — |

### 参加

| メソッド | パス | 内容 | ログイン |
| --- | --- | --- | --- |
| POST | `/api/events/{id}/participation` | 参加する | 要 |
| DELETE | `/api/events/{id}/participation` | 参加を取り消す | 要 |
| GET | `/api/events/{id}/participants` | 参加者の一覧 | 要（主催者） |
| POST | `/api/events/{id}/waitlist` | キャンセル待ちをする | 要 |
| DELETE | `/api/events/{id}/waitlist` | キャンセル待ちをやめる | 要 |
| PUT | `/api/events/{id}/bookmark` | 「気になる」に入れる | 要 |
| DELETE | `/api/events/{id}/bookmark` | 「気になる」から外す | 要 |
| GET | `/api/me/events` | 自分のイベント（`kind` は `JOINED`・`HOSTING`・`BOOKMARKED`） | 要 |

### コメント・通知

| メソッド | パス | 内容 | ログイン |
| --- | --- | --- | --- |
| GET | `/api/events/{id}/comments` | コメントの一覧 | — |
| POST | `/api/events/{id}/comments` | コメントを書く | 要 |
| DELETE | `/api/comments/{id}` | 自分のコメントを削除 | 要 |
| GET | `/api/me/notifications` | 通知の一覧 | 要 |
| GET | `/api/me/notifications/unread-count` | 未読の数 | 要 |
| POST | `/api/me/notifications/read` | `upTo` までを読んだことにする | 要 |

### ユーザーと自分の設定

| メソッド | パス | 内容 | ログイン |
| --- | --- | --- | --- |
| PUT | `/api/users/me` | メールアドレス・パスワードを変える | 要 |
| DELETE | `/api/users/me` | アカウントを削除 | 要 |
| GET | `/api/users/{id}/icon` | アイコン画像 | — |
| PATCH | `/api/me/profile` | 表示名・自己紹介・お知らせメールの設定 | 要 |
| PUT | `/api/me/icon` | アイコンを変える | 要 |
| DELETE | `/api/me/icon` | アイコンを外す | 要 |
| GET | `/api/me/sessions` | ログイン中の端末 | 要 |
| DELETE | `/api/me/sessions` | ほかの端末をすべてログアウト | 要 |
| DELETE | `/api/me/sessions/{id}` | 選んだ端末をログアウト | 要 |
| GET | `/api/me/two-factor` | 2段階認証の状態 | 要 |
| POST | `/api/me/two-factor/setup` | 設定を始める | 要 |
| POST | `/api/me/two-factor/enable` | 有効にする | 要 |
| POST | `/api/me/two-factor/recovery-codes` | リカバリーコードを作り直す | 要 |
| DELETE | `/api/me/two-factor` | 外す | 要 |
| GET | `/api/me/restrictions` | ブロック・ミュートしている人 | 要 |
| PUT | `/api/me/restrictions/{kind}/{userId}` | `BLOCK`・`MUTE` する | 要 |
| DELETE | `/api/me/restrictions/{kind}/{userId}` | 解除する | 要 |

### 通報と管理者

管理者は、環境変数 `ADMIN_EMAILS` のメールアドレスで決めます。管理者でない人には 404 を返します。

| メソッド | パス | 内容 | ログイン |
| --- | --- | --- | --- |
| POST | `/api/reports` | イベントかコメントを通報する | 要 |
| GET | `/api/admin/reports` | 通報の一覧 | 管理者 |
| POST | `/api/admin/reports/{id}/handled` | 対応済みにする | 管理者 |
| PUT | `/api/admin/events/{id}/hidden` | イベントを非表示にする | 管理者 |
| DELETE | `/api/admin/events/{id}/hidden` | イベントの非表示をやめる | 管理者 |
| PUT | `/api/admin/comments/{id}/hidden` | コメントを非表示にする | 管理者 |
| DELETE | `/api/admin/comments/{id}/hidden` | コメントの非表示をやめる | 管理者 |

## 主な入力の決まり

| 項目 | 決まり |
| --- | --- |
| パスワード | 8〜72文字。72バイトまで（全角は1文字3バイト） |
| 表示名・自己紹介 | 50文字・200文字まで |
| イベントのタイトル・説明 | 100文字・2000文字まで |
| 開始・終了 | 終了は開始より後で、3年以内。投稿するときと開始を変えるときは、開始もこれからの日時 |
| 会場 | `online` が `false` なら `prefecture` と `place`、`true` なら `onlineUrl` が要る |
| 定員 | 1〜1000人。省くと定員なし。参加している人数より少なくはできない |
| カテゴリ | `MUSIC`、`SPORTS`、`STUDY`、`LOCAL`、`OTHER` |
| イベントの画像 | JPEG か PNG、5MB まで、縦横それぞれ8192ピクセルまで |
| アイコン | JPEG か PNG、1MB まで |
| コメント | 500文字まで |

## API を変えたとき

仕様書と画面の型はコードから作ります。手では直しません。

```powershell
cd backend
mvn test "-Dtest=OpenApiDocTest" "-Dopenapi.update=true"
```

- ログインなしで使える API には `@PublicApi` を付けます。付けないと、ログインが必要になります。
- 返すエラーは `@ApiErrors` に書きます。
- イベントを読む API は、必ず [EventAccess](../backend/src/main/java/com/eventinvite/api/event/EventAccess.java) を通します。見てよい人の決まりが、ここにまとまっています。
- API を足したり消したりしたら、このページの一覧も直します。
