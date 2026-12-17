package com.eventinvite.api.event;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface EventRepository extends JpaRepository<Event, Long>, JpaSpecificationExecutor<Event> {

    @EntityGraph(attributePaths = "host")
    Optional<Event> findWithHostById(Long id);

    @EntityGraph(attributePaths = "host")
    Optional<Event> findWithHostByInviteCode(String inviteCode);

    /** 変える前に行をロックする。同時に来た変更(編集と中止など)は、順に行われる */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Event e where e.id = :id")
    Optional<Event> findByIdForUpdate(@Param("id") Long id);

    @Query("select e from Event e where e.image.key = :key")
    Optional<Event> findByImageKey(@Param("key") String key);

    /** アカウントを消す人が主催するイベントの画像。DB から消えたあとで、置き場所からも消すために先に読む */
    @Query("select e.image.key from Event e where e.host.id = :hostId and e.image.key is not null")
    List<String> findImageKeysByHostId(@Param("hostId") String hostId);
}
