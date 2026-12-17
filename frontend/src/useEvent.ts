import { useCallback, useEffect, useState } from "react";
import { api, ApiError, errorMessage } from "./api";
import type { EventResponse } from "./api-schema";

type State = { event: EventResponse | null; missing: boolean; error: string | null };
const EMPTY: State = { event: null, missing: false, error: null };

/** 1件のイベントを読む。viewer(ログインしている人)が変わったら、見せてよい内容も変わるので読み直す */
export function useEvent(path: string, viewer: string | undefined) {
  const [state, setState] = useState<State>(EMPTY);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let stale = false;
    setState(EMPTY);
    api<EventResponse>(path)
      .then((event) => !stale && setState({ ...EMPTY, event }))
      .catch((e) => {
        if (stale) return;
        // /events/文字 のような URL は 400 になるが、見る人にとっては「見つからない」と同じ
        const missing = e instanceof ApiError && (e.status === 404 || e.status === 400);
        setState({ ...EMPTY, missing, error: missing ? null : errorMessage(e) });
      });
    return () => {
      stale = true;
    };
  }, [path, viewer, attempt]);

  const setEvent = useCallback((event: EventResponse) => setState({ ...EMPTY, event }), []);
  const retry = useCallback(() => setAttempt((n) => n + 1), []);
  return { ...state, setEvent, retry };
}
