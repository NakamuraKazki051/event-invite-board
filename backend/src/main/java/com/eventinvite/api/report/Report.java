package com.eventinvite.api.report;

import com.eventinvite.api.comment.Comment;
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

/** イベントかコメントへの通報 */
@Entity
@Table(name = "reports")
public class Report {

    public static final int DETAIL_MAX = 500;

    public enum Reason {
        SPAM, INAPPROPRIATE, HARASSMENT, OTHER
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reporter_id", nullable = false)
    private User reporter;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "comment_id")
    private Comment comment;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private Reason reason;

    @Column(length = DETAIL_MAX)
    private String detail;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant handledAt;

    protected Report() {
    }

    public Report(User reporter, Event event, Comment comment, Reason reason, String detail, Instant now) {
        this.reporter = reporter;
        this.event = event;
        this.comment = comment;
        this.reason = reason;
        this.detail = detail;
        this.createdAt = now;
    }

    public Long getId() {
        return id;
    }

    public User getReporter() {
        return reporter;
    }

    public Event getEvent() {
        return event;
    }

    public Comment getComment() {
        return comment;
    }

    public Reason getReason() {
        return reason;
    }

    public String getDetail() {
        return detail;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public boolean isHandled() {
        return handledAt != null;
    }
}
