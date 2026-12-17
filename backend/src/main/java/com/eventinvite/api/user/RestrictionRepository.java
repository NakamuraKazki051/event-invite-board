package com.eventinvite.api.user;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface RestrictionRepository extends JpaRepository<Restriction, Long> {

    @Query("select count(r) > 0 from Restriction r where r.owner.id = :ownerId and r.target.id = :targetId and r.kind = :kind")
    boolean exists(@Param("ownerId") String ownerId, @Param("targetId") String targetId, @Param("kind") Restriction.Kind kind);

    /** ブロックかミュートをしているか(相手のことを自分の画面に出さないか) */
    @Query("select count(r) > 0 from Restriction r where r.owner.id = :ownerId and r.target.id = :targetId")
    boolean isHidden(@Param("ownerId") String ownerId, @Param("targetId") String targetId);

    /** 新しく付けたものから */
    @Query("select r from Restriction r join fetch r.target where r.owner.id = :ownerId order by r.id desc")
    List<Restriction> findByOwner(@Param("ownerId") String ownerId);

    @Modifying
    @Query("delete from Restriction r where r.owner.id = :ownerId and r.target.id = :targetId and r.kind = :kind")
    int remove(@Param("ownerId") String ownerId, @Param("targetId") String targetId, @Param("kind") Restriction.Kind kind);
}
