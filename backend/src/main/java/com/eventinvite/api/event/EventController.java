package com.eventinvite.api.event;

import com.eventinvite.api.auth.CurrentUser;
import com.eventinvite.api.common.ApiErrors;
import com.eventinvite.api.common.ApiException;
import com.eventinvite.api.common.OpenApiConfig;
import com.eventinvite.api.common.PublicApi;
import com.eventinvite.api.common.RateLimiter;
import com.eventinvite.api.event.EventDtos.EventPage;
import com.eventinvite.api.event.EventDtos.EventRequest;
import com.eventinvite.api.event.EventDtos.EventResponse;
import com.eventinvite.api.image.ImageStorage;
import com.eventinvite.api.notification.Notification;
import com.eventinvite.api.notification.Notifier;
import com.eventinvite.api.user.UserRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.Instant;

/** イベントの投稿・編集・中止・一覧・詳細・招待リンク */
@RestController
@RequestMapping("/api")
@Tag(name = OpenApiConfig.TAG_EVENT)
public class EventController {

    static final int CREATES = 20;
    private static final Duration CREATE_WINDOW = Duration.ofHours(1);

    private final EventRepository events;
    private final EventAccess access;
    private final EventViews views;
    private final ParticipationRepository participations;
    private final UserRepository users;
    private final Notifier notifier;
    private final Waitlist waitlist;
    private final CurrentUser currentUser;
    private final RateLimiter rateLimiter;
    private final WaitlistRepository waitlistEntries;
    private final ImageStorage images;

    public EventController(EventRepository events, EventAccess access, EventViews views,
                           ParticipationRepository participations, UserRepository users, Notifier notifier, Waitlist waitlist, CurrentUser currentUser,
                           RateLimiter rateLimiter, WaitlistRepository waitlistEntries, ImageStorage images) {
        this.waitlistEntries = waitlistEntries;
        this.images = images;
        this.events = events;
        this.access = access;
        this.views = views;
        this.participations = participations;
        this.users = users;
        this.notifier = notifier;
        this.waitlist = waitlist;
        this.currentUser = currentUser;
        this.rateLimiter = rateLimiter;
    }

    @Operation(operationId = "listEvents", summary = "公開イベントの一覧・検索",
            description = "終わっていない公開イベントを、開始の近い順に20件ずつ返す。招待制のイベントは、主催者にも出さない。"
                    + "ログインしていれば、ブロック・ミュートしている人のイベントも除く")
    @PublicApi
    @ApiErrors(400)
    @GetMapping("/events")
    @Transactional(readOnly = true)
    public EventPage list(
            @Parameter(description = "キーワード。空白で区切ると、すべてを含むもの(5語まで)") @RequestParam(required = false) String q,
            @Parameter(description = "今日から何日後までに始まるか") @RequestParam(required = false) Integer days,
            @RequestParam(required = false) Boolean online,
            @RequestParam(required = false) String prefecture,
            @RequestParam(required = false) Category category,
            @Parameter(description = "前のページの nextCursor") @RequestParam(required = false) String cursor,
            HttpServletRequest httpRequest) {
        if (q != null && q.length() > EventSearch.QUERY_MAX) {
            throw ApiException.badRequest("キーワードは100文字以内で入力してください");
        }
        if (days != null && (days < 0 || days > EventSearch.DAYS_MAX)) {
            throw ApiException.badRequest("期間が不正です");
        }
        String viewerId = currentUser.optional(httpRequest);
        Specification<Event> matching = new EventSearch(q, days, online, prefecture, category).matching(Instant.now());
        return views.page(matching.and(EventSearch.notHiddenFrom(viewerId)), cursor, false, viewerId);
    }

    @Operation(operationId = "getEvent", summary = "イベントの詳細",
            description = "招待制のイベントは、主催者と参加している人以外には 404(招待された人は getInvitedEvent で見る)")
    @PublicApi
    @ApiErrors(404)
    @GetMapping("/events/{id}")
    @Transactional(readOnly = true)
    public EventResponse get(@PathVariable Long id, HttpServletRequest httpRequest) {
        String viewerId = currentUser.optional(httpRequest);
        return views.response(access.visible(id, viewerId), viewerId);
    }

    @Operation(operationId = "getInvitedEvent", summary = "招待リンクのイベントの詳細",
            description = "リンクが作り直されていれば 404")
    @PublicApi
    @ApiErrors(404)
    @GetMapping("/invites/{code}")
    @Transactional(readOnly = true)
    public EventResponse getInvited(@PathVariable String code, HttpServletRequest httpRequest) {
        String viewerId = currentUser.optional(httpRequest);
        return views.response(access.visibleByInvite(code, viewerId), viewerId);
    }

    @Operation(operationId = "createEvent", summary = "イベントを投稿する",
            description = "画像は、投稿したあとに putEventImage で付ける。1人1時間に20回まで")
    @ApiErrors({400, 429})
    @PostMapping("/events")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public EventResponse create(@Valid @RequestBody EventRequest request, HttpServletRequest httpRequest) {
        String userId = currentUser.require(httpRequest);
        Instant now = Instant.now();
        Event.Details details = EventInput.check(request, null, now);
        if (!rateLimiter.tryAcquire("event-create:" + userId, CREATES, CREATE_WINDOW)) {
            throw ApiException.tooManyRequests("投稿の回数が多すぎます。1時間ほど待ってからもう一度お試しください");
        }
        Event event = events.save(new Event(users.findById(userId).orElseThrow(), details, now));
        return views.response(event, userId);
    }

    @Operation(operationId = "updateEvent", summary = "イベントを編集する", description = "主催者だけ。中止・終了したイベントは 409")
    @ApiErrors({400, 403, 404, 409})
    @PutMapping("/events/{id}")
    @Transactional
    public EventResponse update(@PathVariable Long id, @Valid @RequestBody EventRequest request,
                                HttpServletRequest httpRequest) {
        String userId = currentUser.require(httpRequest);
        Event event = access.lockForChange(id, userId);
        Event.Details details = EventInput.check(request, event, Instant.now());
        long joined = participations.countByEvent(id);
        if (details.capacity() != null && details.capacity() < joined) {
            throw ApiException.badRequest("すでに" + joined + "人が参加しています。定員は" + joined + "人以上にしてください");
        }
        if (event.movesTo(details)) {
            notifier.toParticipants(event, Notification.Kind.EVENT_CHANGED);
        }
        Instant earliest = Instant.now().plus(ReminderMails.BEFORE);
        if (!event.getStartsAt().equals(details.startsAt()) && details.startsAt().isAfter(earliest)) {
            participations.resetReminders(id);
        }
        event.change(details);
        // 定員を増やした分だけ、待っている人を繰り上げる
        waitlist.fillLocked(event);
        return views.response(event, userId);
    }

    @Operation(operationId = "cancelEvent", summary = "イベントを中止する",
            description = "主催者だけ。イベントは消えず「中止」と表示される。元には戻せない")
    @ApiErrors({403, 404, 409})
    @PostMapping("/events/{id}/cancel")
    @Transactional
    public EventResponse cancel(@PathVariable Long id, HttpServletRequest httpRequest) {
        String userId = currentUser.require(httpRequest);
        Event event = access.lockForChange(id, userId);
        event.cancel(Instant.now());
        notifier.toParticipants(event, Notification.Kind.EVENT_CANCELLED);
        return views.response(event, userId);
    }

    @Operation(operationId = "deleteEvent", summary = "イベントを削除する",
            description = "主催者だけ。参加する人とキャンセル待ちの人がいなければ、中止・終了したものも消せる。"
                    + "コメント・気になる・通知・画像も一緒に消え、元には戻せない。参加する人がいるときと、運営が対応する前の通報があるときは 409(中止を使う)")
    @ApiErrors({403, 404, 409})
    @DeleteMapping("/events/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void delete(@PathVariable Long id, HttpServletRequest httpRequest) {
        String userId = currentUser.require(httpRequest);
        Event event = access.lockForDelete(id, userId);
        // 何も知らせずに消えると参加する人が困るので、その場合は中止してもらう
        if (participations.countByEvent(id) > 0 || waitlistEntries.countByEvent(id) > 0) {
            throw ApiException.conflict("参加する人がいるイベントは削除できません。中止してください");
        }
        String imageKey = event.getImage() == null ? null : event.getImage().key();
        // 参加・コメントなどは DB が一緒に消す(ON DELETE CASCADE)
        events.delete(event);
        if (imageKey != null) {
            // 画像は DB を消し終わってから消す(途中で失敗しても、表示中のイベントの画像は残る)
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    images.deleteQuietly(imageKey);
                }
            });
        }
    }

    @Operation(operationId = "renewInviteCode", summary = "招待リンクを作り直す",
            description = "主催者だけ。前のリンクは使えなくなる。招待制でないイベントは 409")
    @ApiErrors({403, 404, 409})
    @PostMapping("/events/{id}/invite-code")
    @Transactional
    public EventResponse renewInviteCode(@PathVariable Long id, HttpServletRequest httpRequest) {
        String userId = currentUser.require(httpRequest);
        Event event = access.lockForChange(id, userId);
        if (!event.isInviteOnly()) {
            throw ApiException.conflict("招待制のイベントではありません");
        }
        event.renewInviteCode();
        return views.response(event, userId);
    }
}
