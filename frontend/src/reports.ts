import type { ReportRequest } from "./api-schema";

/** 通報の理由。並びは選択肢の順 */
export const REASONS: Record<ReportRequest["reason"], string> = {
  SPAM: "宣伝・詐欺",
  INAPPROPRIATE: "不適切な内容",
  HARASSMENT: "嫌がらせ",
  OTHER: "その他",
};
