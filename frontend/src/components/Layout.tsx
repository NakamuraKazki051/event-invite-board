import { Link, NavLink, Outlet } from "react-router";
import { errorMessage } from "../api";
import { useAuth } from "../auth";
import { useFeedback } from "../feedback";
import { useUnreadCount } from "../unread";

/** すべての画面の共通部分: 上部に固定するヘッダーと、各画面。ログインしていない人にも見せる */
export function Layout() {
  const { me, loading, logout } = useAuth();
  const { showError } = useFeedback();
  const unread = useUnreadCount(me?.id);

  return (
    <>
      <header className="header">
        <div className="header-inner">
          <Link to="/" className="logo">
            イベント招待掲示板
          </Link>
          {/* ログイン中か分かるまでは出さない(一瞬だけ「ログイン」が見えないように) */}
          {!loading && (
            <nav aria-label="メニュー">
              {me ? (
                <>
                  <NavLink to="/notifications">
                    通知
                    {unread > 0 && <span className="unread-count">{unread > 99 ? "99+" : unread}</span>}
                  </NavLink>
                  <NavLink to="/me/events">マイページ</NavLink>
                  <NavLink to="/settings">設定</NavLink>
                  <button type="button" onClick={() => logout().catch((e) => showError(errorMessage(e)))}>
                    ログアウト
                  </button>
                  <Link to="/events/new" className="post">
                    投稿する
                  </Link>
                </>
              ) : (
                <>
                  <NavLink to="/login">ログイン</NavLink>
                  <Link to="/register" className="post">
                    新規登録
                  </Link>
                </>
              )}
            </nav>
          )}
        </div>
      </header>
      <main>
        <Outlet />
      </main>
    </>
  );
}
