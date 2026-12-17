import { Link } from "react-router";

export function NotFoundPage() {
  return (
    <div className="empty">
      <h1>ページが見つかりません</h1>
      <p>リンクが正しいか確かめてください。</p>
      <Link to="/" className="button">
        トップに戻る
      </Link>
    </div>
  );
}
