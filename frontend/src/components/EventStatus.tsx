import { Link } from "react-router";

type Props = { missing: boolean; error: string | null; retry: () => void };

/** イベントを読み込み中・読めなかったときの表示 */
export function EventStatus({ missing, error, retry }: Props) {
  if (missing) {
    return (
      <div className="empty">
        <h1>イベントが見つかりません</h1>
        <p>リンクが作り直されたか、招待された人だけが見られるイベントです。主催者にリンクを確かめてください。</p>
        <Link className="button" to="/">
          イベントを探す
        </Link>
      </div>
    );
  }
  if (error) {
    return (
      <div className="empty">
        <p>{error}</p>
        <button type="button" className="button" onClick={retry}>
          もう一度読み込む
        </button>
      </div>
    );
  }
  return <p className="empty">読み込み中…</p>;
}
