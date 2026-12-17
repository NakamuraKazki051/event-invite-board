package com.eventinvite.api.user;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, String> {
    boolean existsByEmail(String email);
    Optional<User> findByEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") String id);

    /** 確認されなかった登録を消す。ログインできないので、イベントなどは持っていない */
    @Modifying
    @Transactional
    @Query("delete from User u where u.emailVerifiedAt is null and u.createdAt < :before")
    void deleteUnverifiedBefore(@Param("before") Instant before);

    /**
     * 認証アプリのコードの時間枠を使ったことにする。前に使った枠より新しいときだけ書き換え、書き換えた行数を返す。
     * 確かめと書き換えを1つの UPDATE で行うので、同じコードを同時に送られても通るのは1回だけ
     */
    @Modifying
    @Query("update User u set u.totpLastStep = :step where u.id = :id and u.totpLastStep < :step")
    int claimTotpStep(@Param("id") String id, @Param("step") long step);
}
