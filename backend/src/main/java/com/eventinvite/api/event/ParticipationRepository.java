package com.eventinvite.api.event;

import com.eventinvite.api.user.User;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Set;

public interface ParticipationRepository extends JpaRepository<Participation, Long> {

    record EventCount(Long eventId, long count) {
    }

    @Query("select count(p) from Participation p where p.event.id = :eventId")
    long countByEvent(@Param("eventId") Long eventId);

    @Query("select count(p) > 0 from Participation p where p.event.id = :eventId and p.user.id = :userId")
    boolean isJoined(@Param("eventId") Long eventId, @Param("userId") String userId);

    /** 一覧に出すイベントの参加人数をまとめて数える。0人のイベントは返らない */
    @Query("select p.event.id as eventId, count(p) as count from Participation p where p.event.id in :eventIds group by p.event.id")
    List<EventCount> countByEvents(@Param("eventIds") Collection<Long> eventIds);

    @Query("select p.event.id from Participation p where p.user.id = :userId and p.event.id in :eventIds")
    Set<Long> findJoinedEventIds(@Param("userId") String userId, @Param("eventIds") Collection<Long> eventIds);

    /** 参加した順 */
    @Query("select u from Participation p join p.user u where p.event.id = :eventId order by p.id")
    List<User> findParticipants(@Param("eventId") Long eventId, Limit limit);

    /** まだ終わっていない、参加しているイベント */
    @Query("select p.event.id from Participation p where p.user.id = :userId and p.event.endsAt > :now order by p.event.id")
    List<Long> findUpcomingEventIds(@Param("userId") String userId, @Param("now") Instant now);

    /** until までに始まるイベントで、まだお知らせメールを送っていない参加 */
    @Query("""
            select p from Participation p join fetch p.user join fetch p.event e
            where p.remindedAt is null and e.startsAt > :now and e.startsAt <= :until
              and e.cancelledAt is null and e.hiddenAt is null order by e.startsAt, p.id""")
    List<Participation> findToRemind(@Param("now") Instant now, @Param("until") Instant until, Limit limit);

    @Modifying
    @Query("update Participation p set p.remindedAt = :now where p.id = :id and p.remindedAt is null")
    int markReminded(@Param("id") Long id, @Param("now") Instant now);

    /** 開始が先に延びたので、お知らせメールをもう一度送る */
    @Modifying
    @Query("update Participation p set p.remindedAt = null where p.event.id = :eventId")
    int resetReminders(@Param("eventId") Long eventId);

    /** 主催者が相手をブロックしたとき、まだ終わっていないイベントから外す */
    @Modifying
    @Query("""
            delete from Participation p where p.user.id = :userId
              and p.event.id in (select e.id from Event e where e.host.id = :hostId and e.endsAt > :now)""")
    int removeFromUpcomingEvents(@Param("hostId") String hostId, @Param("userId") String userId, @Param("now") Instant now);

    @Modifying
    @Query("delete from Participation p where p.event.id = :eventId and p.user.id = :userId")
    int deleteByEventAndUser(@Param("eventId") Long eventId, @Param("userId") String userId);
}
