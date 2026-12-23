package com.eventinvite.api.report;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface ReportRepository extends JpaRepository<Report, Long> {

    /** 新しい順 */
    @Query("""
            select r from Report r join fetch r.reporter join fetch r.event e join fetch e.host
            left join fetch r.comment c left join fetch c.user
            where r.id < :before and ((:handled = true and r.handledAt is not null)
              or (:handled = false and r.handledAt is null))
            order by r.id desc""")
    List<Report> findPage(@Param("before") long before, @Param("handled") boolean handled, Limit limit);

    @Query("select count(r) from Report r where r.handledAt is null")
    long countOpen();

    @Query("select count(r) > 0 from Report r where r.event.id = :eventId")
    boolean existsForEvent(@Param("eventId") Long eventId);

    /** イベントかそのコメントに、まだ対応していない通報がある */
    @Query("select count(r) > 0 from Report r where r.event.id = :eventId and r.handledAt is null")
    boolean existsOpenForEvent(@Param("eventId") Long eventId);

    /** 同じ人の、まだ対応していない通報 */
    @Query("select r from Report r where r.reporter.id = :reporterId and r.event.id = :eventId and r.handledAt is null")
    List<Report> findOpen(@Param("reporterId") String reporterId, @Param("eventId") Long eventId);

    @Modifying
    @Query("update Report r set r.handledAt = :now where r.id = :id and r.handledAt is null")
    int markHandled(@Param("id") Long id, @Param("now") Instant now);

    @Modifying
    @Query("update Report r set r.handledAt = :now where r.event.id = :eventId and r.comment is null and r.handledAt is null")
    int markEventHandled(@Param("eventId") Long eventId, @Param("now") Instant now);

    @Modifying
    @Query("update Report r set r.handledAt = :now where r.comment.id = :commentId and r.handledAt is null")
    int markCommentHandled(@Param("commentId") Long commentId, @Param("now") Instant now);
}
