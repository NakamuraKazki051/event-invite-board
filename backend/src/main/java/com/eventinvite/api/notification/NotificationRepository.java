package com.eventinvite.api.notification;

import com.eventinvite.api.user.User;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    /** 新しい順 */
    @Query("""
            select n from Notification n join fetch n.event left join fetch n.actor
            where n.user.id = :userId and n.id < :before order by n.id desc""")
    List<Notification> findPage(@Param("userId") String userId, @Param("before") long before, Limit limit);

    @Query("select count(n) from Notification n where n.user.id = :userId and n.readAt is null")
    long countUnread(@Param("userId") String userId);

    @Query("""
            select count(n) > 0 from Notification n where n.user.id = :userId and n.kind = :kind
              and n.event.id = :eventId and n.actor.id = :actorId and n.readAt is null""")
    boolean existsUnread(@Param("userId") String userId, @Param("kind") Notification.Kind kind,
                         @Param("eventId") Long eventId, @Param("actorId") String actorId);

    /** 参加している人と、キャンセル待ちの人 */
    @Query("""
            select u from User u where u.id in (select p.user.id from Participation p where p.event.id = :eventId)
              or u.id in (select w.user.id from WaitlistEntry w where w.event.id = :eventId)""")
    List<User> findApplicants(@Param("eventId") Long eventId);

    /** upTo までを読んだことにする。画面を開いたあとに届いたものは、未読のまま残る */
    @Modifying
    @Query("update Notification n set n.readAt = :now where n.user.id = :userId and n.id <= :upTo and n.readAt is null")
    int markRead(@Param("userId") String userId, @Param("upTo") long upTo, @Param("now") Instant now);

    @Modifying
    @Query("delete from Notification n where n.createdAt < :before")
    int deleteBefore(@Param("before") Instant before);
}
