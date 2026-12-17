package com.eventinvite.api.event;

import com.eventinvite.api.image.StoredImage;
import com.eventinvite.api.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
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
import java.util.Objects;

@Entity
@Table(name = "events")
public class Event {

    public static final int TITLE_MAX = 100;
    public static final int DESCRIPTION_MAX = 2000;
    public static final int PLACE_MAX = 200;
    public static final int URL_MAX = 500;
    public static final int CAPACITY_MAX = 1000;

    /** 主催者が入力する内容。確かめ終わったもの(EventInput)だけを渡す */
    public record Details(String title, String description, Category category, Instant startsAt, Instant endsAt,
                          boolean online, String prefecture, String place, String onlineUrl, Integer capacity,
                          boolean inviteOnly) {
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "host_id", nullable = false)
    private User host;

    @Column(nullable = false, length = TITLE_MAX)
    private String title;

    @Column(nullable = false, length = DESCRIPTION_MAX)
    private String description;

    // MySQL の ENUM 型ではなく、文字の列に置く
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private Category category;

    @Column(nullable = false)
    private Instant startsAt;

    @Column(nullable = false)
    private Instant endsAt;

    @Column(nullable = false)
    private boolean online;

    @Column(length = 10)
    private String prefecture;

    @Column(length = PLACE_MAX)
    private String place;

    @Column(length = URL_MAX)
    private String onlineUrl;

    private Integer capacity;

    @Column(nullable = false)
    private boolean inviteOnly;

    @Column(length = InviteCodes.LENGTH)
    private String inviteCode;

    private Instant cancelledAt;

    private Instant hiddenAt;

    @Embedded
    private StoredImage image;

    @Column(nullable = false)
    private Instant createdAt;

    protected Event() {
    }

    public Event(User host, Details details, Instant now) {
        this.host = host;
        this.createdAt = now;
        apply(details);
    }

    public void change(Details details) {
        apply(details);
    }

    /** 参加する人に知らせるべき変更か。日時か場所が変わるとき(説明などの直しでは知らせない) */
    public boolean movesTo(Details details) {
        return !startsAt.equals(details.startsAt()) || !endsAt.equals(details.endsAt()) || online != details.online()
                || !Objects.equals(prefecture, details.prefecture()) || !Objects.equals(place, details.place())
                || !Objects.equals(onlineUrl, details.onlineUrl());
    }

    private void apply(Details details) {
        title = details.title();
        description = details.description();
        category = details.category();
        startsAt = details.startsAt();
        endsAt = details.endsAt();
        online = details.online();
        prefecture = details.prefecture();
        place = details.place();
        onlineUrl = details.onlineUrl();
        capacity = details.capacity();
        inviteOnly = details.inviteOnly();
        if (inviteOnly && inviteCode == null) {
            inviteCode = InviteCodes.create();
        }
    }

    /** 新しい招待リンクにする。前のリンクは使えなくなる */
    public void renewInviteCode() {
        inviteCode = InviteCodes.create();
    }

    public void cancel(Instant at) {
        if (cancelledAt == null) {
            cancelledAt = at;
        }
    }

    public boolean isHostedBy(String userId) {
        return host.getId().equals(userId);
    }

    public boolean isOver(Instant now) {
        return !endsAt.isAfter(now);
    }

    public Long getId() {
        return id;
    }

    public User getHost() {
        return host;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public Category getCategory() {
        return category;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getEndsAt() {
        return endsAt;
    }

    public boolean isOnline() {
        return online;
    }

    public String getPrefecture() {
        return prefecture;
    }

    public String getPlace() {
        return place;
    }

    public String getOnlineUrl() {
        return onlineUrl;
    }

    public Integer getCapacity() {
        return capacity;
    }

    public boolean isInviteOnly() {
        return inviteOnly;
    }

    public String getInviteCode() {
        return inviteCode;
    }

    public boolean isCancelled() {
        return cancelledAt != null;
    }

    /** 管理者が非表示にしているか */
    public boolean isHidden() {
        return hiddenAt != null;
    }

    public void setHiddenAt(Instant hiddenAt) {
        this.hiddenAt = hiddenAt;
    }

    public StoredImage getImage() {
        return image;
    }

    public void setImage(StoredImage image) {
        this.image = image;
    }
}
