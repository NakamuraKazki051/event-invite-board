import { useEffect, useState } from "react";
import { useLocation } from "react-router";
import { api } from "./api";
import type { UnreadCount } from "./api-schema";

const CHANGED = "notifications-read";

/** 通知を読んだことにしたら呼ぶ。ヘッダーの数を数え直す */
export function unreadChanged() {
  window.dispatchEvent(new Event(CHANGED));
}

/** 未読の通知の数。画面を移るたびに数え直す。数えられなくても、ほかの操作の邪魔はしない */
export function useUnreadCount(viewer: string | undefined): number {
  const { pathname } = useLocation();
  const [count, setCount] = useState(0);
  useEffect(() => {
    setCount((prev) => (viewer ? prev : 0));
    if (!viewer) return;
    let stale = false;
    const refresh = () =>
      api<UnreadCount>("/api/me/notifications/unread-count")
        .then((found) => !stale && setCount(found.count))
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
