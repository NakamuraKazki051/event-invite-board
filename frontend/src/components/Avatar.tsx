import { iconUrl } from "../api";
import type { Me } from "../types";

type Props = {
  user: Pick<Me, "id" | "displayName" | "iconUpdatedAt">;
  large?: boolean;
  /** 設定画面で、保存前に選んだ画像を見せるとき */
  previewSrc?: string | null;
};

/** アイコン画像。無ければ表示名の頭文字の丸 */
export function Avatar({ user, large = false, previewSrc }: Props) {
  const src = previewSrc !== undefined ? previewSrc : iconUrl(user);
  return (
    <div className={large ? "avatar large" : "avatar"} aria-hidden="true">
      {src ? <img src={src} alt="" /> : ([...user.displayName][0] ?? "?")}
    </div>
  );
}
