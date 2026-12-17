package com.eventinvite.api.event;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Set;

public interface BookmarkRepository extends JpaRepository<Bookmark, Long> {

    @Query("select b.event.id from Bookmark b where b.user.id = :userId and b.event.id in :eventIds")
    Set<Long> findBookmarkedEventIds(@Param("userId") String userId, @Param("eventIds") Collection<Long> eventIds);

    @Modifying
    @Query("delete from Bookmark b where b.event.id = :eventId and b.user.id = :userId")
    int deleteByEventAndUser(@Param("eventId") Long eventId, @Param("userId") String userId);
}
