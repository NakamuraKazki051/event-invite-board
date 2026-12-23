package com.eventinvite.api.event;

import com.eventinvite.api.common.Admins;
import com.eventinvite.api.common.ApiException;
import com.eventinvite.api.report.ReportRepository;
import com.eventinvite.api.user.Restriction;
import com.eventinvite.api.user.RestrictionRepository;
import org.springframework.stereotype.Component;

import java.time.Instant;

/** 誰がイベントを見てよいか・変えてよいかの決まり。イベントを読むところは、必ずここを通す */
@Component
public class EventAccess {

    private final EventRepository events;
    private final ParticipationRepository participations;
    private final RestrictionRepository restrictions;
    private final WaitlistRepository waitlist;
    private final ReportRepository reports;
    private final Admins admins;

    public EventAccess(EventRepository events, ParticipationRepository participations,
                       RestrictionRepository restrictions, WaitlistRepository waitlist, ReportRepository reports,
                       Admins admins) {
        this.events = events;
        this.participations = participations;
        this.restrictions = restrictions;
        this.waitlist = waitlist;
        this.reports = reports;
        this.admins = admins;
    }

    /** 無いイベントと見せられないイベントで、同じ応答にする(招待制のイベントがあることも知らせない) */
    static ApiException notFound() {
        return ApiException.notFound("イベントが見つかりません");
    }

    /** 招待コード無しで見る。招待制のイベントは、主催者と参加している人だけが見られる */
    public Event visible(Long id, String viewerId) {
        return visible(id, viewerId, null);
    }

    /** 招待制のイベントは、招待コードが合っている人も見られる */
    public Event visible(Long id, String viewerId, String inviteCode) {
        Event event = events.findWithHostById(id).orElseThrow(EventAccess::notFound);
        requireVisible(event, viewerId, inviteCode);
        return event;
    }

    /** 主催者にブロックされている人は、参加もコメントもできない */
    public void requireNotBlocked(Event event, String userId) {
        if (restrictions.exists(event.getHost().getId(), userId, Restriction.Kind.BLOCK)) {
            throw ApiException.forbidden("このイベントには、参加やコメントができません");
        }
    }

    /** 主催者が変えるために、行をロックして読む。中止・終了したイベントは変えられない */
    public Event lockForChange(Long id, String userId) {
        Event event = events.findByIdForUpdate(id).orElseThrow(EventAccess::notFound);
        requireVisible(event, userId, null);
        if (!event.isHostedBy(userId)) {
            throw ApiException.forbidden("主催者だけが操作できます");
        }
        requireOpen(event);
        return event;
    }

    /** 削除のために、行をロックして読む。中止・終了したものも消せる(運営が非表示にしたものと、対応前の通報があるものは、確認のため消させない) */
    public Event lockForDelete(Long id, String userId) {
        Event event = events.findByIdForUpdate(id).orElseThrow(EventAccess::notFound);
        requireVisible(event, userId, null);
        if (!event.isHostedBy(userId)) {
            throw ApiException.forbidden("主催者だけが操作できます");
        }
        if (event.isHidden()) {
            throw ApiException.conflict("このイベントは、運営が非表示にしています");
        }
        // 消すと通報の記録も消え、運営が確かめられなくなる
        if (reports.existsOpenForEvent(id)) {
            throw ApiException.conflict("運営が通報を確認しているため、今は削除できません。中止はできます");
        }
        return event;
    }

    /** 参加・取り消しのために、行をロックして読む。参加人数が変わる操作は、イベントごとに順に行われる */
    public Event lockForParticipation(Long id, String userId, String inviteCode) {
        Event event = events.findByIdForUpdate(id).orElseThrow(EventAccess::notFound);
        requireVisible(event, userId, inviteCode);
        requireOpen(event);
        return event;
    }

    /** 招待リンクで見る。リンクが作り直されていれば 404 */
    public Event visibleByInvite(String inviteCode, String viewerId) {
        Event event = events.findWithHostByInviteCode(inviteCode).orElseThrow(EventAccess::notFound);
        requireVisible(event, viewerId, inviteCode);
        return event;
    }

    private void requireVisible(Event event, String viewerId, String inviteCode) {
        if (event.isHostedBy(viewerId)) {
            return;
        }
        boolean visible = !event.isHidden() && (!event.isInviteOnly()
                || event.getInviteCode().equals(inviteCode)
                || viewerId != null && (participations.isJoined(event.getId(), viewerId)
                        || waitlist.isWaiting(event.getId(), viewerId)));
        if (!visible && !isReviewer(event, viewerId)) {
            throw notFound();
        }
    }

    /** 管理者は、非表示にしたものと通報されたものだけを確かめられる(関係のない招待制のイベントは見られない) */
    private boolean isReviewer(Event event, String viewerId) {
        return admins.isAdmin(viewerId) && (event.isHidden() || reports.existsForEvent(event.getId()));
    }

    private static void requireOpen(Event event) {
        if (event.isHidden()) {
            throw ApiException.conflict("このイベントは、運営が非表示にしています");
        }
        if (event.isCancelled()) {
            throw ApiException.conflict("このイベントは中止になっています");
        }
        if (event.isOver(Instant.now())) {
            throw ApiException.conflict("このイベントは終了しています");
        }
    }
}
