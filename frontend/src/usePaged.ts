import { useCallback, useEffect, useRef, useState } from "react";
import { errorMessage } from "./api";

export type Page<T> = { items: T[]; next: string | null; total: number };

/**
 * 「もっと見る」で続きを読む一覧。key(検索の条件など)が変わったら先頭から読み直し、
 * 前の条件の応答が後から届いても捨てる。読み直す間は、ちらつかないよう前の一覧を残す
 */
export function usePaged<T extends { id: string }>(key: string, fetchPage: (cursor: string | null) => Promise<Page<T>>) {
  const [items, setItems] = useState<T[]>([]);
  const [next, setNext] = useState<string | null>(null);
  const [total, setTotal] = useState<number | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const generation = useRef(0);
  const fetchRef = useRef(fetchPage);
  fetchRef.current = fetchPage;

  const load = useCallback(async (cursor: string | null) => {
    const current = generation.current;
    setLoading(true);
    setError(null);
    try {
      const page = await fetchRef.current(cursor);
      if (current !== generation.current) return;
      setItems((prev) => {
        if (cursor === null) return page.items;
        // 読んでいる間に日時の変更などでずれても、同じ項目を2回出さない
        const seen = new Set(prev.map((item) => item.id));
        return [...prev, ...page.items.filter((item) => !seen.has(item.id))];
      });
      setNext(page.next);
      setTotal(page.total);
    } catch (e) {
      if (current === generation.current) setError(errorMessage(e));
    } finally {
      if (current === generation.current) setLoading(false);
    }
  }, []);

  const reload = useCallback(() => {
    generation.current++;
    void load(null);
  }, [load]);

  useEffect(reload, [key, reload]);

  const loadMore = () => {
    if (!loading && next !== null) void load(next);
  };

  return { items, total, hasMore: next !== null, loading, error, loadMore, reload };
}
