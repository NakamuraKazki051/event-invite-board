package com.eventinvite.api.comment;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface CommentRepository extends JpaRepository<Comment, Long> {

    /** before より前のコメントを、新しい順に。viewerId の人がブロック・ミュートしている人のものは除く */
    @Query("""
            select c from Comment c join fetch c.user
            where c.event.id = :eventId and c.id < :before and c.hiddenAt is null
              and not exists (select r.id from Restriction r where r.owner.id = :viewerId and r.target.id = c.user.id)
            order by c.id desc""")
    List<Comment> findPage(@Param("eventId") Long eventId, @Param("before") long before,
                           @Param("viewerId") String viewerId, Limit limit);

    @Modifying
    @Query("delete from Comment c where c.id = :id and c.user.id = :userId")
    int deleteOwn(@Param("id") Long id, @Param("userId") String userId);
}
