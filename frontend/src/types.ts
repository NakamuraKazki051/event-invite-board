// API の応答の形。中身は API 仕様書から自動で作った api-schema.ts にあり、ここでは画面で使う名前を付けるだけ。
// サーバーの形が変わると api-schema.ts が作り直され、合わない画面のコードは型の確かめ(tsc)で分かる
import type * as Api from "./api-schema";

/** ログインしている本人(メールアドレスを含む) */
export type Me = Api.UserResponse;
