# イベント招待掲示板

イベントを告知し、参加者を集める掲示板です（学習用）。イベントごとに「全員に公開」か「招待した人だけ」を選べます。

技術構成は React 19 + Spring Boot 4.1（Java 25）+ MySQL 8.4 です。

今あるのは、登録・ログイン（メール確認、2段階認証、パスワード再設定）、ユーザー設定、イベント（投稿、編集、中止、画像、一覧、検索、招待リンク）、参加表明とマイページ、コメント、ブロックとミュート、通知、カレンダー（月表示と .ics）、気になる、キャンセル待ち、通報と管理者による非表示、前日のお知らせメールです。[計画書](./docs/plan.md)の機能はすべてあります。

通報に対応する管理者は、環境変数 `ADMIN_EMAILS`（カンマ区切りのメールアドレス）で決めます。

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
| `docs/plan.md` | 計画書（機能、技術、進め方） |
| `docs/openapi.yaml` | API 仕様書。コードから作る。起動中は http://localhost:8080/swagger-ui.html でも見られる |
| `prototype/` | 画面の見本（HTML/CSS/JS、仮のデータ）。`index.html` をブラウザで開くだけで動く |

ログインまわりのコードは [RaiseLine](https://github.com/NakamuraKazki051/RaiseLine) から写しました。
