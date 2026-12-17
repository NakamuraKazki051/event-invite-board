package com.eventinvite.api.event;

import com.eventinvite.api.user.Restriction;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 一覧の条件。終わっていない公開イベントだけを、キーワード・期間・場所・カテゴリで絞り込む */
record EventSearch(String q, Integer days, Boolean online, String prefecture, Category category) {

    static final int QUERY_MAX = 100;
    static final int DAYS_MAX = 366;
    private static final int WORDS_MAX = 5;
    private static final char ESCAPE = '!';
    static final ZoneId JAPAN = ZoneId.of("Asia/Tokyo");

    Specification<Event> matching(Instant now) {
        return (event, query, cb) -> {
            List<Predicate> all = new ArrayList<>();
            all.add(cb.isFalse(event.get("inviteOnly")));
            all.add(cb.isNull(event.get("hiddenAt")));
            all.add(cb.greaterThan(event.get("endsAt"), now));
            if (days != null) {
                // 「7日以内」は、日本時間で7日後の日の終わりまで
                Instant limit = LocalDate.ofInstant(now, JAPAN).plusDays(days + 1L).atStartOfDay(JAPAN).toInstant();
                all.add(cb.lessThan(event.get("startsAt"), limit));
            }
            if (online != null) {
                all.add(cb.equal(event.get("online"), online));
            }
            if (prefecture != null && !prefecture.isBlank()) {
                all.add(cb.equal(event.get("prefecture"), prefecture));
            }
            if (category != null) {
                all.add(cb.equal(event.get("category"), category));
            }
            for (String word : words()) {
                // 参加URLは見てよい人が限られるので、検索にも使わない
                all.add(cb.or(contains(cb, event.get("title"), word), contains(cb, event.get("description"), word),
                        contains(cb, event.get("place"), word), contains(cb, event.get("prefecture"), word)));
            }
            return cb.and(all.toArray(Predicate[]::new));
        };
    }

    /** 見ている人がブロック・ミュートしている主催者のイベントを除く */
    static Specification<Event> notHiddenFrom(String viewerId) {
        return (event, query, cb) -> {
            if (viewerId == null) {
                return cb.conjunction();
            }
            Subquery<String> hidden = query.subquery(String.class);
            Root<Restriction> restriction = hidden.from(Restriction.class);
            hidden.select(restriction.get("target").get("id"))
                    .where(cb.equal(restriction.get("owner").get("id"), viewerId));
            return cb.not(event.get("host").get("id").in(hidden));
        };
    }

    static Specification<Event> hostedBy(String userId) {
        return (event, query, cb) -> cb.equal(event.get("host").get("id"), userId);
    }

    static Specification<Event> joinedBy(String userId) {
        return linkedBy(Participation.class, userId);
    }

    static Specification<Event> waitedBy(String userId) {
        return linkedBy(WaitlistEntry.class, userId);
    }

    /** 管理者が非表示にしたイベントを除く */
    static Specification<Event> shown() {
        return (event, query, cb) -> cb.isNull(event.get("hiddenAt"));
    }

    static Specification<Event> bookmarkedBy(String userId) {
        return linkedBy(Bookmark.class, userId);
    }

    /** 参加・気になるのように、event と user を持つ表に行があるイベント */
    private static Specification<Event> linkedBy(Class<?> link, String userId) {
        return (event, query, cb) -> {
            Subquery<Long> linked = query.subquery(Long.class);
            Root<?> row = linked.from(link);
            linked.select(row.get("event").get("id")).where(cb.equal(row.get("user").get("id"), userId));
            return event.get("id").in(linked);
        };
    }

    private List<String> words() {
        if (q == null || q.isBlank()) {
            return List.of();
        }
        // 全角の空白でも区切る
        return List.of(q.strip().split("[\\s\\u3000]+", WORDS_MAX));
    }

    private static Predicate contains(CriteriaBuilder cb, Expression<String> column, String word) {
        String escaped = word.replace("!", "!!").replace("%", "!%").replace("_", "!_");
        // 大文字と小文字を区別しない(MySQL の照合順序と同じ動きを、テストの H2 でもする)
        return cb.like(cb.lower(column), "%" + escaped.toLowerCase(Locale.ROOT) + "%", ESCAPE);
    }
}
