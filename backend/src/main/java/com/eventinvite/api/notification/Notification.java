package com.eventinvite.api.notification;

import com.eventinvite.api.event.Event;
import com.eventinvite.api.user.User;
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

@Entity
@Table(name = "notifications")
public class Notification {

    public enum Kind {
        /** キャンセル待ちから参加に繰り上がった */
        PROMOTED,
        /** 自分のイベントを管理者が非表示にした */
        EVENT_HIDDEN,
        /** 参加する・キャンセル待ちのイベントの日時か場所が変わった */
        EVENT_CHANGED,
        /** 参加する・キャンセル待ちのイベントが中止になった */
        EVENT_CANCELLED,
        /** 自分のイベントに参加した人がいる */
        JOINED,
        /** 自分のイベントにコメントが付いた */
        COMMENTED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 30)
    private Kind kind;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_id")
    private User actor;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant readAt;

    protected Notification() {
    }

    public Notification(User user, Kind kind, Event event, User actor, Instant now) {
        this.user = user;
        this.kind = kind;
        this.event = event;
        this.actor = actor;
        this.createdAt = now;
    }

    public Long getId() {
        return id;
    }

    public Kind getKind() {
        return kind;
    }

    public Event getEvent() {
        return event;
    }

    public User getActor() {
        return actor;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public boolean isRead() {
        return readAt != null;
    }
}
