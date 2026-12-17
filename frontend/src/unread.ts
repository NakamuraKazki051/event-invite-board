import { useEffect, useState } from "react";
import { useLocation } from "react-router";
import { api } from "./api";
import type { UnreadCount } from "./api-schema";

const NONE: UnreadCount = { count: 0, openReports: null };
const CHANGED = "notifications-read";

/** 通知を読んだことにしたり、通報に対応したりしたら呼ぶ。ヘッダーの数を数え直す */
export function unreadChanged() {
  window.dispatchEvent(new Event(CHANGED));
}

/** 未読の通知の数と、管理者には未対応の通報の数。画面を移るたびに数え直す。数えられなくても、ほかの操作の邪魔はしない */
export function useUnreadCount(viewer: string | undefined): UnreadCount {
  const { pathname } = useLocation();
  const [count, setCount] = useState(NONE);
  useEffect(() => {
    setCount((prev) => (viewer ? prev : NONE));
    if (!viewer) return;
    let stale = false;
    const refresh = () =>
      api<UnreadCount>("/api/me/notifications/unread-count")
        .then((found) => !stale && setCount(found))
        .catch(() => {});
    void refresh();
    window.addEventListener(CHANGED, refresh);
    return () => {
      stale = true;
      window.removeEventListener(CHANGED, refresh);
    };
  }, [viewer, pathname]);
  return count;
}
