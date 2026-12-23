# イベント招待掲示板

イベントを告知し、参加者を集める掲示板です（学習用）。イベントごとに「全員に公開」か「招待した人だけ」を選べます。

技術構成は React 19 + Spring Boot 4.1（Java 25）+ MySQL 8.4 です。

今あるのは、登録・ログイン（メール確認、2段階認証、パスワード再設定）、ユーザー設定、イベント（投稿、編集、中止、画像、一覧、検索、招待リンク）、参加表明とマイページ、コメント、ブロックとミュート、通知、カレンダー（月表示と .ics）、気になる、キャンセル待ち、通報と管理者による非表示、前日のお知らせメールです。[計画書](./docs/plan.md)の機能はすべてあります。

通報に対応する管理者は、環境変数 `ADMIN_EMAILS`（カンマ区切りのメールアドレス）で決めます。

## 動いているところ

![イベント招待掲示板の操作の様子](./docs/media/demo.gif)

登録 → メール確認 → ログイン → 招待制のイベントを画像付きで投稿 → 招待リンクから別の人が参加してコメント → マイページ → カレンダー → 一覧、の順に操作しています（約40秒）。[MP4 で見る](./docs/media/demo.mp4)

## 技術スタック

| 分類 | 使ったもの | バージョン |
| --- | --- | --- |
| 画面 | React / React DOM | 19.3.1 |
| | React Router | 8.5.5 |
| | TypeScript | 7.0.2 |
| | Vite（+ @vitejs/plugin-react 6.3.1） | 8.4.4 |
| | qrcode（招待リンクの QR コード） | 1.5.4 |
| API | Java | 25 |
| | Spring Boot（Web、Data JPA、Validation、Mail） | 4.1.1 |
| | Flyway（テーブルの作成） | Spring Boot 4.1.1 に合わせたもの |
| | springdoc-openapi（Swagger UI） | 3.2.0 |
| | Nimbus JOSE + JWT（ログインのトークン） | 10.9.1 |
| | AWS SDK for Java（S3 に画像を置く） | 2.57.8 |
| DB | MySQL | 8.4 |
| テスト | Vitest / Testing Library（React） / jsdom | 5.1.2 / 16.3.3 / 31.3.0 |
| | JUnit（Spring Boot Test）+ H2 | Spring Boot 4.1.1 に合わせたもの |
| | Playwright | 1.65.2 |
| | oxlint / Checkstyle | 1.98.0 / 14.5.0 |
| 実行環境 | Node.js | 24 |
| | Maven | 3.9 |
| | Docker（手元の MySQL） | Docker Desktop |
| AWS | Terraform（AWS provider ~> 6.0） | 1.11 以上 |
| | S3、CloudFront、ALB、ECS Fargate、RDS（MySQL 8.4） | — |
| CI | GitHub Actions | — |

## 動かし方

Docker Desktop、JDK 25、Maven、Node.js 24 が必要です。

```powershell
docker compose up -d                      # MySQL（ポート 3308）
cd frontend; npm ci; npm run build; cd ..  # 画面
cd backend; mvn package -DskipTests       # 画面入りの jar
$env:APP_PUBLIC_URL = 'http://localhost:8080'
java -jar target/event-invite-api-0.1.0.jar
```

http://localhost:8080 を開きます。イベントの画像は `backend/data/` に置かれます。手元ではメールを送らず、確認や再設定のリンクはアプリのログに出ます。終わったら `docker compose stop` で DB を止めます。

画面を直しながら試すときは、`frontend` で `npm run dev` を実行して http://localhost:5173 を開きます（API は 8080 に中継します）。

## テスト

```powershell
cd backend; mvn test checkstyle:check        # API（H2 を使うので Docker は要らない）
cd frontend; npm run lint; npm test          # 画面
./e2e/run.ps1                                # 本物の jar・MySQL・Chrome をつないだ結合テスト
```

API を変えたら、`backend` で `mvn test "-Dtest=OpenApiDocTest" "-Dopenapi.update=true"` を実行して、仕様書と画面の型を作り直します。

## 構成

| フォルダ | 中身 |
| --- | --- |
| `backend/` | API（Spring Boot）。テーブルは `src/main/resources/db/migration` の SQL で作る |
| `frontend/` | 画面（React） |
| `e2e/` | 結合テスト（Playwright） |
| `infra/terraform/` | AWS で動かすための Terraform とスクリプト（EC2 なし。使うときだけ作る）。[使い方](./infra/terraform/README.md) |
| `docs/media/` | README の動画（`demo.gif`、`demo.mp4`） |
| `docs/plan.md` | 計画書（機能、技術、進め方） |
| `docs/openapi.yaml` | API 仕様書。コードから作る。起動中は http://localhost:8080/swagger-ui.html でも見られる |
| `prototype/` | 画面の見本（HTML/CSS/JS、仮のデータ）。`index.html` をブラウザで開くだけで動く |

## 主なファイル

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
| 資料 | [計画書](./docs/plan.md)、[API 仕様書](./docs/openapi.yaml) |

ログインまわりのコードは [RaiseLine](https://github.com/NakamuraKazki051/RaiseLine) から写しました。
