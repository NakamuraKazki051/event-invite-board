# インフラの説明

AWS の環境が「どうつながっていて、なぜそうしたか」をまとめています。作り方・消し方・料金・確認のコマンドは [infra/terraform/README.md](../infra/terraform/README.md) にあります。

## 方針

- **使うときだけ作り、終わったら消す。** 無料プランのクレジットで動かすためです。
- **自分で管理するサーバー（EC2）を持たない。** アプリは Fargate、画面は S3 で動かします。
- **インターネットからの入り口は CloudFront の1つだけ。** ALB も DB も S3 も、直接は開けません。

## 全体の構成

```mermaid
flowchart LR
    user[ブラウザ] -->|HTTPS| cf[CloudFront]
    cf -->|画面| web[(S3 画面)]
    subgraph vpc[デフォルト VPC・東京]
        alb[ALB 非公開] -->|8080| app[Fargate<br>Spring Boot]
        app -->|3306| db[(RDS MySQL 8.4)]
    end
    cf -->|"/api/* VPC オリジン"| alb
    app -->|イベントの画像| images[(S3 画像)]
    artifacts[(S3 デプロイ用)] -->|起動時に app.jar| app
    ssm[Parameter Store] -->|起動時に秘密の値| app
    app -->|メール| gmail[Gmail]
    app -->|ログ| cw[CloudWatch]
    cw -->|アラーム| sns[SNS]
```

| 部品 | 役割 | Terraform |
| --- | --- | --- |
| CloudFront | HTTPS の入り口。画面は S3、`/api/*` はアプリへ振り分ける | [cloudfront.tf](../infra/terraform/cloudfront.tf) |
| ALB | タスクが入れ替わっても、動いているほうへ届ける | [alb.tf](../infra/terraform/alb.tf) |
| ECS Fargate | アプリを動かす（ARM、0.5 vCPU、1GB、1タスク） | [ecs.tf](../infra/terraform/ecs.tf) |
| RDS | MySQL 8.4（`db.t4g.micro`、シングル AZ、20GB） | [rds.tf](../infra/terraform/rds.tf) |
| S3（画面・デプロイ用） | ビルドした画面と `app.jar` | [s3.tf](../infra/terraform/s3.tf) |
| S3（画像）・SNS | 環境を消しても残すもの | [storage/main.tf](../infra/terraform/storage/main.tf) |
| CloudWatch | ログ、指標、アラーム | [monitoring.tf](../infra/terraform/monitoring.tf) |

## リクエストの流れ

**画面**：CloudFront → S3。`/events/1` のような拡張子の無い URL は、CloudFront Functions が `index.html` に置き換えます。どの画面を出すかは React Router が決めます。

**API**：CloudFront → ALB → アプリ → RDS。CloudFront は `/api/*` をキャッシュせず、Cookie とヘッダーをそのまま渡します。画面と API が同じオリジンなので、ログインの Cookie がそのまま使えます。

キャッシュの長さは、[deploy.ps1](../infra/terraform/deploy.ps1) がファイルごとに付けます。

| ファイル | キャッシュ | 理由 |
| --- | --- | --- |
| `assets/` の中 | 1年 | 名前に中身のハッシュが入り、中身が変われば名前も変わる |
| `index.html` など | 毎回確かめる | デプロイした画面をすぐ出すため |

## ネットワークと守り

| 相手 | 受け付ける通信 |
| --- | --- |
| ALB | CloudFront の IP から80番だけ |
| アプリのタスク | ALB から8080番だけ |
| RDS | アプリのタスクから3306番だけ |
| S3（画面） | 自分の CloudFront だけ（OAC） |
| S3（画像） | 公開しない。アプリが、IAM ロールで `event-images/` の中だけを読み書きする |

- **秘密のヘッダー：** CloudFront は `X-Origin-Verify` を付けて ALB へ渡します。アプリは、値が違えば 403 を返します。ALB の設定を間違えて外から届くようになっても断れるように、二重に守っています。
- **ALB の死活確認が 403 で正常：** 死活確認には秘密のヘッダーが無いので、アプリが動いていれば 403 が返ります。
- **タスクにパブリック IP がある：** コンテナのイメージの取得や Gmail への送信で、外へ出るためです。NAT ゲートウェイの料金を避けています。入ってくる通信は、上の表のとおり ALB からだけです。
- **利用者の IP：** `X-Forwarded-For` の最後の1つを使います。ALB が書き足さないよう `preserve` にしています。登録の回数制限がこの IP を使います。
- **CloudFront と ALB の間、ALB とアプリの間は HTTP** です。VPC オリジンでつなぐので、インターネットは通りません。

## 秘密の値

| 値 | 作るところ | Terraform の state |
| --- | --- | --- |
| DB のパスワード | `terraform apply` のとき | 残らない |
| JWT の鍵 | `terraform apply` のとき | 残る |
| 秘密のヘッダーの値 | `terraform apply` のとき | 残る |
| Gmail のアドレスとアプリパスワード | 手で1回登録する | 残らない |

どれも Parameter Store に暗号化して置き、タスクの起動時に環境変数として渡します。state はこの PC にだけ保存し、Git には入れません。JWT の鍵は環境を作り直すと変わるので、全員がログインし直しになります。

## 消えるもの・残るもの

| もの | `down.ps1` のあと |
| --- | --- |
| CloudFront、ALB、Fargate、画面と `app.jar` の S3 | 消える（ビルドし直せる） |
| ログ、指標、アラーム | 消える |
| DB の中身 | スナップショットとして1つ残り、次の `up.ps1` で復元される |
| イベントの画像 | S3 に残る |
| アラームの通知先（SNS） | 残る（メールの確認を毎回しなくて済むように） |
| Gmail の設定 | 残る |

画像と通知先は `storage/` に分け、state も別にしています。アイコンの画像は S3 ではなく DB にあるので、スナップショットに入ります。

## デプロイの流れ

GitHub Actions はテストだけを行い、デプロイはしません。デプロイは、この PC から `deploy.ps1` で行います。

```mermaid
flowchart LR
    build[この PC でビルド] --> jar[app.jar を S3 へ]
    jar --> task[新しいタスクを起動]
    task --> flyway[Flyway がテーブルを更新]
    flyway --> swap[死活確認が通ったら<br>古いタスクを止める]
    swap --> page[画面を S3 へ]
    page --> clear[CloudFront の<br>キャッシュを消す]
    clear --> check[CloudFront 経由で確認]
```

- コンテナのイメージは自分では作りません。公開の Java のイメージで、起動のたびに S3 から取った `app.jar` を動かします。
- 入れ替えのあいだだけ、タスクが2つになります。新しいタスクが起動に失敗しても、古いタスクは動き続けます。
- **前のアプリへ自動では戻りません**（`rollback = false`）。S3 の `app.jar` は上書きされるので、戻すときは前のコードでビルドし直してデプロイします。

## 監視

アプリのログは1行1件の JSON で、CloudWatch Logs の `/event-invite/app` に7日間残ります。ログの中身から指標を作り、アラームにしています。

| アラーム | 鳴る条件 | 最初に見るところ |
| --- | --- | --- |
| `event-invite-app-down` | 1分ごとの生存のログが、3分続けて届かない | ECS のイベント、RDS の状態 |
| `event-invite-errors` | ERROR のログが5分で5件を超えた | `level` が `ERROR` のログ |
| `event-invite-slow` | 1秒以上かかったリクエストが10分で20件を超えた | ログの `path` と `duration_ms` |
| `event-invite-mail` | メールを1通でも送れなかった | Gmail のアプリパスワード、送信数の上限 |
| `event-invite-memory` | メモリの平均が90%を超える状態が10分続いた | タスクのメモリの設定 |

- `app-down` だけは、回復したときにも知らせます。環境を作った直後に OK のメールが1通届くのは正常です。
- メールで受け取るには、`storage/terraform.tfvars` に `alarm_email = "..."` と書いて `up.ps1` を実行し、AWS から届くメールで承認します。書かなければ、どこにも通知しません。
- 利用者から問い合わせがあったときは、応答の `X-Request-Id` の値で、ログの `request_id` を探します。

## 今の構成でできないこと

学習用に料金を抑えた構成なので、一般公開するなら見直しが要ります。

| 制約 | 理由 | 公開するなら |
| --- | --- | --- |
| タスクを2つ以上に増やせない | 回数の制限をアプリのメモリに持つ | 回数を Redis など外に置く |
| DB が止まるとアプリも止まる | シングル AZ | マルチ AZ にする |
| 作り直すと URL が変わる | CloudFront の標準のドメイン | 独自ドメインを使う |
| state がこの PC にしかない | 1人で使うため | S3 に置いてロックする |
| 前のアプリにすぐ戻せない | `app.jar` を上書きする | 版ごとに名前を分けて置く |
