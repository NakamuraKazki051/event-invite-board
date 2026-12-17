package com.eventinvite.api.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

/** ブロックとミュート */
@Entity
@Table(name = "restrictions")
public class Restriction {

    public enum Kind {
        /** 自分のイベントへの参加とコメントを断る。相手のものを自分の画面に出さないのは、ミュートと同じ */
        BLOCK,
        /** 相手のイベントとコメントを、自分の画面に出さない */
        MUTE
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private User owner;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "target_id", nullable = false)
    private User target;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 10)
    private Kind kind;

    @Column(nullable = false)
    private Instant createdAt;

    protected Restriction() {
    }

    public Restriction(User owner, User target, Kind kind, Instant now) {
        this.owner = owner;
        this.target = target;
        this.kind = kind;
        this.createdAt = now;
    }

    public User getTarget() {
        return target;
    }

    public Kind getKind() {
        return kind;
    }
}
