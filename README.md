# イベント招待掲示板

イベントを告知し、参加者を集める掲示板です（学習用）。イベントごとに「全員に公開」か「招待した人だけ」を選べます。

![イベント招待掲示板の操作の様子](./docs/media/demo.gif)

登録してから、招待制のイベントを投稿し、招待された人が参加するまでの操作です（約40秒）。[MP4 で見る](./docs/media/demo.mp4)

## できること

| 分類 | 機能 |
| --- | --- |
| イベント | 投稿、編集、中止、画像、一覧、検索、招待リンク |
| 参加 | 参加表明、キャンセル待ち、気になる、マイページ、カレンダー（月表示と .ics） |
| やりとり | コメント、通知、前日のお知らせメール |
| アカウント | 登録（メール確認）、ログイン、2段階認証、パスワード再設定、ユーザー設定 |
| 安全 | ブロック、ミュート、通報、管理者による非表示 |

## 技術スタック

| 分類 | 使ったもの |
| --- | --- |
| 画面 | React 19、TypeScript、Vite、React Router |
| API | Java 25、Spring Boot 4.1、Flyway |
| DB | MySQL 8.4 |
| テスト | JUnit、Vitest、Playwright |
| AWS | CloudFront、S3、ALB、ECS Fargate、RDS（Terraform で作る） |
| CI | GitHub Actions |

## 資料

| 資料 | 内容 |
| --- | --- |
| [計画書](./docs/plan.md) | 機能の詳しい内容と、進め方 |
| [API の説明](./docs/api.md) | ログイン、エラー、回数の制限、API の一覧 |
| [API 仕様書](./docs/openapi.yaml) | 項目ごとの細かい形（コードから作る） |
| [インフラの説明](./docs/infrastructure.md) | AWS の構成図、通信の守り、デプロイ、監視 |
| [AWS の使い方](./infra/terraform/README.md) | 環境の作り方・消し方、料金 |

## 動かし方

Docker Desktop、JDK 25、Maven、Node.js 24 が必要です。

```powershell
docker compose up -d                       # MySQL（ポート 3308）
cd frontend; npm ci; npm run build; cd ..  # 画面
cd backend; mvn package -DskipTests        # 画面入りの jar
$env:APP_PUBLIC_URL = 'http://localhost:8080'
java -jar target/event-invite-api-0.1.0.jar
```

http://localhost:8080 を開きます。終わったら `docker compose stop` で DB を止めます。

- 手元ではメールを送りません。確認や再設定のリンクは、アプリのログに出ます。
- 通報に対応する管理者は、環境変数 `ADMIN_EMAILS`（カンマ区切りのメールアドレス）で決めます。
- 画面を直しながら試すときは、`frontend` で `npm run dev` を実行して http://localhost:5173 を開きます。

## テスト

```powershell
cd backend; mvn test checkstyle:check; cd ..       # API（Docker は要らない）
cd frontend; npm run lint; npm test; cd ..         # 画面
./e2e/run.ps1                                      # 画面・API・DB をつないだ結合テスト
```

## フォルダ

| フォルダ | 中身 |
| --- | --- |
| `backend/` | API（Spring Boot）とテーブルの SQL |
| `frontend/` | 画面（React） |
| `e2e/` | 結合テスト（Playwright） |
| `infra/terraform/` | AWS の設定とスクリプト |
| `docs/` | 資料と動画 |
| `prototype/` | 最初に作った画面の見本。`index.html` を開くだけで動く |

<details>
<summary>機能ごとの主なファイル（押すと開きます）</summary>

### API（`backend/src/main/java/com/eventinvite/api/`）

| 機能 | ファイル |
| --- | --- |
| 起動・設定 | [EventInviteApplication.java](./backend/src/main/java/com/eventinvite/api/EventInviteApplication.java)、[application.yml](./backend/src/main/resources/application.yml) |
| 登録・ログイン | [AuthController.java](./backend/src/main/java/com/eventinvite/api/auth/AuthController.java)、[TokenService.java](./backend/src/main/java/com/eventinvite/api/auth/TokenService.java)、[LoginInterceptor.java](./backend/src/main/java/com/eventinvite/api/auth/LoginInterceptor.java) |
| メール確認 | [EmailVerificationService.java](./backend/src/main/java/com/eventinvite/api/auth/EmailVerificationService.java)、[GmailVerificationMailer.java](./backend/src/main/java/com/eventinvite/api/auth/GmailVerificationMailer.java) |
| パスワード再設定 | [PasswordResetController.java](./backend/src/main/java/com/eventinvite/api/auth/PasswordResetController.java)、[PasswordResetService.java](./backend/src/main/java/com/eventinvite/api/auth/PasswordResetService.java) |
| 2段階認証 | [TwoFactorController.java](./backend/src/main/java/com/eventinvite/api/auth/TwoFactorController.java)、[TwoFactorService.java](./backend/src/main/java/com/eventinvite/api/auth/TwoFactorService.java)、[Totp.java](./backend/src/main/java/com/eventinvite/api/auth/Totp.java) |
| ログイン中の端末 | [SessionController.java](./backend/src/main/java/com/eventinvite/api/auth/SessionController.java) |
| ユーザー設定・退会 | [MeController.java](./backend/src/main/java/com/eventinvite/api/user/MeController.java)、[AccountController.java](./backend/src/main/java/com/eventinvite/api/user/AccountController.java)、[UserController.java](./backend/src/main/java/com/eventinvite/api/user/UserController.java) |
| ブロック・ミュート | [RestrictionController.java](./backend/src/main/java/com/eventinvite/api/user/RestrictionController.java)、[RestrictionService.java](./backend/src/main/java/com/eventinvite/api/user/RestrictionService.java) |
| イベント（投稿・編集・中止・削除・検索） | [EventController.java](./backend/src/main/java/com/eventinvite/api/event/EventController.java)、[Event.java](./backend/src/main/java/com/eventinvite/api/event/Event.java)、[EventSearch.java](./backend/src/main/java/com/eventinvite/api/event/EventSearch.java) |
| 公開範囲と招待リンク | [EventAccess.java](./backend/src/main/java/com/eventinvite/api/event/EventAccess.java)、[InviteCodes.java](./backend/src/main/java/com/eventinvite/api/event/InviteCodes.java) |
| イベントの画像 | [EventImageController.java](./backend/src/main/java/com/eventinvite/api/event/EventImageController.java)、[LocalImageStorage.java](./backend/src/main/java/com/eventinvite/api/image/LocalImageStorage.java)、[S3ImageStorage.java](./backend/src/main/java/com/eventinvite/api/image/S3ImageStorage.java) |
| 参加表明 | [ParticipationController.java](./backend/src/main/java/com/eventinvite/api/event/ParticipationController.java) |
| キャンセル待ち | [WaitlistController.java](./backend/src/main/java/com/eventinvite/api/event/WaitlistController.java)、[Waitlist.java](./backend/src/main/java/com/eventinvite/api/event/Waitlist.java) |
| 気になる | [BookmarkController.java](./backend/src/main/java/com/eventinvite/api/event/BookmarkController.java) |
| カレンダー（.ics） | [CalendarController.java](./backend/src/main/java/com/eventinvite/api/event/CalendarController.java)、[ICalendar.java](./backend/src/main/java/com/eventinvite/api/event/ICalendar.java) |
| 前日のお知らせメール | [ReminderMails.java](./backend/src/main/java/com/eventinvite/api/event/ReminderMails.java) |
| コメント | [CommentController.java](./backend/src/main/java/com/eventinvite/api/comment/CommentController.java) |
| 通知 | [NotificationController.java](./backend/src/main/java/com/eventinvite/api/notification/NotificationController.java)、[Notifier.java](./backend/src/main/java/com/eventinvite/api/notification/Notifier.java) |
| 通報・管理者 | [ReportController.java](./backend/src/main/java/com/eventinvite/api/report/ReportController.java)、[AdminController.java](./backend/src/main/java/com/eventinvite/api/report/AdminController.java)、[Admins.java](./backend/src/main/java/com/eventinvite/api/common/Admins.java) |
| 共通（エラー、回数制限など） | [GlobalExceptionHandler.java](./backend/src/main/java/com/eventinvite/api/common/GlobalExceptionHandler.java)、[RateLimiter.java](./backend/src/main/java/com/eventinvite/api/common/RateLimiter.java)、[WebConfig.java](./backend/src/main/java/com/eventinvite/api/common/WebConfig.java) |
| テーブル（SQL） | [V1 ユーザー](./backend/src/main/resources/db/migration/V1__users.sql)、[V2 イベント](./backend/src/main/resources/db/migration/V2__events.sql)、[V3 参加](./backend/src/main/resources/db/migration/V3__participations.sql)、[V4 コメント・ブロック](./backend/src/main/resources/db/migration/V4__comments_and_restrictions.sql)、[V5 気になる・通知](./backend/src/main/resources/db/migration/V5__bookmarks_and_notifications.sql)、[V6 キャンセル待ち・通報・お知らせ](./backend/src/main/resources/db/migration/V6__waitlist_reports_and_reminders.sql) |

### 画面（`frontend/src/`）

| 画面・部品 | ファイル |
| --- | --- |
| 入口・ルーティング | [main.tsx](./frontend/src/main.tsx)、[App.tsx](./frontend/src/App.tsx) |
| API の呼び出し・ログイン状態 | [api.ts](./frontend/src/api.ts)、[api-schema.ts](./frontend/src/api-schema.ts)、[auth.tsx](./frontend/src/auth.tsx) |
| 一覧・検索 | [HomePage.tsx](./frontend/src/pages/HomePage.tsx)、[EventList.tsx](./frontend/src/components/EventList.tsx) |
| イベントの詳細・招待リンク | [EventPage.tsx](./frontend/src/pages/EventPage.tsx) |
| イベントの投稿・編集 | [EventFormPage.tsx](./frontend/src/pages/EventFormPage.tsx) |
| 参加・キャンセル待ち | [Participation.tsx](./frontend/src/components/Participation.tsx) |
| コメント | [Comments.tsx](./frontend/src/components/Comments.tsx) |
| 通報 | [ReportDialog.tsx](./frontend/src/components/ReportDialog.tsx)、[ReportsPage.tsx](./frontend/src/pages/ReportsPage.tsx)（管理者） |
| 登録・ログイン | [LoginPage.tsx](./frontend/src/pages/LoginPage.tsx)、[VerifyEmailPage.tsx](./frontend/src/pages/VerifyEmailPage.tsx)、[PasswordResetPages.tsx](./frontend/src/pages/PasswordResetPages.tsx) |
| マイページ | [MyEventsPage.tsx](./frontend/src/pages/MyEventsPage.tsx) |
| カレンダー | [CalendarPage.tsx](./frontend/src/pages/CalendarPage.tsx) |
| 通知 | [NotificationsPage.tsx](./frontend/src/pages/NotificationsPage.tsx) |
| 設定 | [SettingsPage.tsx](./frontend/src/pages/SettingsPage.tsx)、[TwoFactorSettings.tsx](./frontend/src/pages/TwoFactorSettings.tsx)、[SessionSettings.tsx](./frontend/src/pages/SessionSettings.tsx)、[RestrictionSettings.tsx](./frontend/src/pages/RestrictionSettings.tsx) |
| 共通の枠・見た目 | [Layout.tsx](./frontend/src/components/Layout.tsx)、[styles.css](./frontend/src/styles.css) |

### テスト・AWS・設定

| 内容 | ファイル |
| --- | --- |
| 結合テスト（Playwright） | [events.spec.ts](./e2e/tests/events.spec.ts)、[participation.spec.ts](./e2e/tests/participation.spec.ts)、[comments.spec.ts](./e2e/tests/comments.spec.ts)、[account.spec.ts](./e2e/tests/account.spec.ts)、[phase2.spec.ts](./e2e/tests/phase2.spec.ts)、[phase3.spec.ts](./e2e/tests/phase3.spec.ts)、[run.ps1](./e2e/run.ps1) |
| AWS（Terraform） | [main.tf](./infra/terraform/main.tf)、[ecs.tf](./infra/terraform/ecs.tf)、[rds.tf](./infra/terraform/rds.tf)、[cloudfront.tf](./infra/terraform/cloudfront.tf)、[alb.tf](./infra/terraform/alb.tf)、[s3.tf](./infra/terraform/s3.tf)、[up.ps1](./infra/terraform/up.ps1)、[deploy.ps1](./infra/terraform/deploy.ps1)、[down.ps1](./infra/terraform/down.ps1) |
| CI | [ci.yml](./.github/workflows/ci.yml) |
| 依存関係 | [pom.xml](./backend/pom.xml)、[frontend/package.json](./frontend/package.json)、[e2e/package.json](./e2e/package.json)、[docker-compose.yml](./docker-compose.yml) |

</details>

## これまでに作ったアプリ

このアプリは4つ目です。作った順に並べています。

| | アプリ | どんなアプリ | 技術 |
| --- | --- | --- | --- |
| 1 | [タスク管理アプリ](https://github.com/NakamuraKazki051/task-manager-app) | やることをカンバンで管理する | HTML / CSS / JavaScript + Spring Boot + PostgreSQL |
| 2 | [収支管理アプリ](https://github.com/NakamuraKazki051/finance-manager-app) | お金の出入りをカンバンで記録する家計簿（タスク管理アプリをもとに作った） | Next.js + Ruby on Rails + MySQL |
| 3 | [RaiseLine](https://github.com/NakamuraKazki051/RaiseLine) | 旧Twitter風の SNS | React + Spring Boot + MySQL |
| 4 | イベント招待掲示板（このアプリ） | イベントを告知して参加者を集める掲示板 | React + Spring Boot + MySQL |

ログインまわりのコードは、RaiseLine から写しました。
