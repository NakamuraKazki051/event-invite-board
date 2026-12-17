package com.eventinvite.api.event;

import com.eventinvite.api.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;

/** 参加表明。1つのイベントに1人1回 */
@Entity
@Table(name = "participations")
public class Participation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false)
    private Instant joinedAt;

    // 前日のお知らせメールを送った時刻。開始まで24時間を切ってから参加した人には送らないので、参加した時刻を入れる
    private Instant remindedAt;

    protected Participation() {
    }

    public Participation(Event event, User user, Instant now) {
        this.event = event;
        this.user = user;
        this.joinedAt = now;
        this.remindedAt = event.getStartsAt().isAfter(now.plus(ReminderMails.BEFORE)) ? null : now;
    }

    public Long getId() {
        return id;
    }

    public Event getEvent() {
        return event;
    }

    public User getUser() {
        return user;
    }
}
