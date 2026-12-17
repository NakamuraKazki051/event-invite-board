package com.eventinvite.api.event;

import com.eventinvite.api.auth.CurrentUser;
import com.eventinvite.api.common.ApiErrors;
import com.eventinvite.api.common.ApiException;
import com.eventinvite.api.common.OpenApiConfig;
import com.eventinvite.api.event.EventDtos.EventPage;
import com.eventinvite.api.event.EventDtos.EventResponse;
import com.eventinvite.api.event.EventDtos.JoinRequest;
import com.eventinvite.api.notification.Notification;
import com.eventinvite.api.notification.Notifier;
import com.eventinvite.api.user.User;
import com.eventinvite.api.user.UserDtos.PublicUser;
import com.eventinvite.api.user.UserRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

/** 参加表明とその取り消し、参加者の一覧、マイページ */
@RestController
@RequestMapping("/api")
@Tag(name = OpenApiConfig.TAG_PARTICIPATION)
public class ParticipationController {

    public enum MyEventKind {
        JOINED, HOSTING, BOOKMARKED
    }

    static final int PARTICIPANTS_MAX = 1000;

    private final ParticipationRepository participations;
    private final EventAccess access;
    private final EventViews views;
    private final UserRepository users;
    private final Notifier notifier;
    private final Waitlist waitlist;
    private final WaitlistRepository waiting;
    private final CurrentUser currentUser;

    public ParticipationController(ParticipationRepository participations, EventAccess access, EventViews views,
                                   UserRepository users, Notifier notifier, Waitlist waitlist, WaitlistRepository waiting,
                                   CurrentUser currentUser) {
        this.participations = participations;
        this.access = access;
        this.views = views;
        this.users = users;
        this.notifier = notifier;
        this.waitlist = waitlist;
        this.waiting = waiting;
        this.currentUser = currentUser;
    }

    @Operation(operationId = "joinEvent", summary = "イベントに参加する",
            description = "招待制のイベントは inviteCode が要る(無い・違うなら 404)。もう参加していれば、そのまま 200。"
                    + "満席・中止・終了・自分が主催するイベントは 409。主催者にブロックされていれば 403")
    @ApiErrors({403, 404, 409})
    @PostMapping("/events/{id}/participation")
    @Transactional
    public EventResponse join(@PathVariable Long id, @Valid @RequestBody JoinRequest request,
                              HttpServletRequest httpRequest) {
        String userId = currentUser.require(httpRequest);
        // 必ず最初に行をロックする。人数を数えてから参加を足すまでに、ほかの人が割り込めなくなる
        // (MySQL は最初に読んだ時点の内容を見せ続けるので、先にほかの表を読むと、待っている間に増えた人を数え損ねる)
        Event event = access.lockForParticipation(id, userId, request.inviteCode());
        if (event.isHostedBy(userId)) {
            throw ApiException.conflict("自分が主催するイベントです");
        }
        access.requireNotBlocked(event, userId);
        waitlist.fillLocked(event);
        if (!participations.isJoined(id, userId)) {
            if (event.getCapacity() != null && participations.countByEvent(id) >= event.getCapacity()) {
                throw ApiException.conflict("満席になりました");
            }
            User user = users.findById(userId).orElseThrow();
            participations.saveAndFlush(new Participation(event, user, Instant.now()));
            waiting.deleteByEventAndUser(id, userId);
            notifier.toHost(event, Notification.Kind.JOINED, user);
        }
        return views.response(event, userId);
    }

    @Operation(operationId = "leaveEvent", summary = "参加を取り消す",
            description = "空いた席には、キャンセル待ちの先頭の人が入る。参加していなければ何もしない。中止・終了したイベントは 409")
    @ApiErrors({404, 409})
    @DeleteMapping("/events/{id}/participation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void leave(@PathVariable Long id, HttpServletRequest httpRequest) {
        String userId = currentUser.require(httpRequest);
        Event event = access.lockForParticipation(id, userId, null);
        participations.deleteByEventAndUser(id, userId);
        waitlist.fillLocked(event);
    }

    @Operation(operationId = "listParticipants", summary = "参加者の一覧", description = "主催者だけ。参加した順に1000人まで")
    @ApiErrors({403, 404})
    @GetMapping("/events/{id}/participants")
    @Transactional(readOnly = true)
    public List<PublicUser> participants(@PathVariable Long id, HttpServletRequest httpRequest) {
        String userId = currentUser.require(httpRequest);
        if (!access.visible(id, userId).isHostedBy(userId)) {
            throw ApiException.forbidden("主催者だけが見られます");
        }
        return participations.findParticipants(id, Limit.of(PARTICIPANTS_MAX)).stream().map(PublicUser::from).toList();
    }

    @Operation(operationId = "listMyEvents", summary = "自分が参加する・主催する・気になるイベント",
            description = "招待制と中止のイベントも含む。これからのものは開始の近い順、終わったものは新しい順に20件ずつ")
    @ApiErrors(400)
    @GetMapping("/me/events")
    @Transactional(readOnly = true)
    public EventPage myEvents(
            @Parameter(description = "JOINED: 参加する(キャンセル待ちも含む) / HOSTING: 主催する / BOOKMARKED: 気になる") @RequestParam MyEventKind kind,
            @Parameter(description = "true なら終わったイベント") @RequestParam(defaultValue = "false") boolean past,
            @Parameter(description = "前のページの nextCursor") @RequestParam(required = false) String cursor,
            HttpServletRequest httpRequest) {
        String userId = currentUser.require(httpRequest);
        Instant now = Instant.now();
        Specification<Event> when = (event, query, cb) -> past
                ? cb.lessThanOrEqualTo(event.get("endsAt"), now) : cb.greaterThan(event.get("endsAt"), now);
        return views.page(when.and(switch (kind) {
            case HOSTING -> EventSearch.hostedBy(userId);
            case JOINED -> EventSearch.joinedBy(userId).or(EventSearch.waitedBy(userId)).and(EventSearch.shown());
            // 後から招待制に変わったイベントは、招待リンクが無いと見られないので出さない
            case BOOKMARKED -> EventSearch.bookmarkedBy(userId).and((event, query, cb) -> cb.isFalse(event.get("inviteOnly")))
                    .and(EventSearch.shown());
        }), cursor, past, userId);
    }
}
