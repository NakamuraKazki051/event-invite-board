package com.eventinvite.api.event;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Set;

public interface WaitlistRepository extends JpaRepository<WaitlistEntry, Long> {

    @Query("select count(w) from WaitlistEntry w where w.event.id = :eventId")
    long countByEvent(@Param("eventId") Long eventId);

    @Query("select count(w) > 0 from WaitlistEntry w where w.event.id = :eventId and w.user.id = :userId")
    boolean isWaiting(@Param("eventId") Long eventId, @Param("userId") String userId);

    /** 何番目か。待っていなければ 0 */
    @Query("""
            select count(w) from WaitlistEntry w where w.event.id = :eventId and w.id <=
              (select mine.id from WaitlistEntry mine where mine.event.id = :eventId and mine.user.id = :userId)""")
    long findPosition(@Param("eventId") Long eventId, @Param("userId") String userId);

    @Query("select w from WaitlistEntry w join fetch w.user where w.event.id = :eventId order by w.id")
    List<WaitlistEntry> findNext(@Param("eventId") Long eventId, Limit limit);

    @Query("select w.event.id from WaitlistEntry w where w.user.id = :userId and w.event.id in :eventIds")
    Set<Long> findWaitingEventIds(@Param("userId") String userId, @Param("eventIds") Collection<Long> eventIds);

    @Modifying
    @Query("delete from WaitlistEntry w where w.event.id = :eventId and w.user.id = :userId")
    int deleteByEventAndUser(@Param("eventId") Long eventId, @Param("userId") String userId);

    /** 主催者が相手をブロックしたとき、まだ終わっていないイベントの待ち行列から外す */
    @Modifying
    @Query("""
            delete from WaitlistEntry w where w.user.id = :userId
              and w.event.id in (select e.id from Event e where e.host.id = :hostId and e.endsAt > :now)""")
    int removeFromUpcomingEvents(@Param("hostId") String hostId, @Param("userId") String userId, @Param("now") Instant now);
}
