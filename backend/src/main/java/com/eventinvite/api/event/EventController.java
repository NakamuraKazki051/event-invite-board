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
import com.eventinvite.api.event.EventDtos.EventSummary;
import com.eventinvite.api.user.UserRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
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
import java.util.List;

/** イベントの投稿・編集・中止・一覧・詳細・招待リンク */
@RestController
@RequestMapping("/api")
@Tag(name = OpenApiConfig.TAG_EVENT)
public class EventController {

    static final int PAGE_SIZE = 20;
    static final int CREATES = 20;
    private static final Duration CREATE_WINDOW = Duration.ofHours(1);

    private final EventRepository events;
    private final EventAccess access;
    private final UserRepository users;
    private final CurrentUser currentUser;
    private final RateLimiter rateLimiter;

    public EventController(EventRepository events, EventAccess access, UserRepository users, CurrentUser currentUser,
                           RateLimiter rateLimiter) {
        this.events = events;
        this.access = access;
        this.users = users;
        this.currentUser = currentUser;
        this.rateLimiter = rateLimiter;
    }

    @Operation(operationId = "listEvents", summary = "公開イベントの一覧・検索",
            description = "終わっていない公開イベントを、開始の近い順に20件ずつ返す。招待制のイベントは、主催者にも出さない")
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
        // 続きがあるか分かるよう、1件多く読む
        List<Event> found = events.findBy(matching.and(EventSearch.after(EventSearch.Cursor.parse(cursor))),
                query -> query.sortBy(Sort.by("startsAt", "id")).limit(PAGE_SIZE + 1).all());
        List<Event> page = found.subList(0, Math.min(found.size(), PAGE_SIZE));
        return new EventPage(page.stream().map(e -> EventSummary.from(e, viewerId)).toList(),
                found.size() > PAGE_SIZE ? EventSearch.Cursor.of(page.getLast()) : null, events.count(matching));
    }

    @Operation(operationId = "getEvent", summary = "イベントの詳細",
            description = "招待制のイベントは、主催者以外には 404(招待された人は getInvitedEvent で見る)")
    @PublicApi
    @ApiErrors(404)
    @GetMapping("/events/{id}")
    @Transactional(readOnly = true)
    public EventResponse get(@PathVariable Long id, HttpServletRequest httpRequest) {
        String viewerId = currentUser.optional(httpRequest);
        return EventResponse.from(access.visible(id, viewerId), viewerId);
    }

    @Operation(operationId = "getInvitedEvent", summary = "招待リンクのイベントの詳細",
            description = "リンクが作り直されていれば 404")
    @PublicApi
    @ApiErrors(404)
    @GetMapping("/invites/{code}")
    @Transactional(readOnly = true)
    public EventResponse getInvited(@PathVariable String code, HttpServletRequest httpRequest) {
        Event event = events.findWithHostByInviteCode(code).orElseThrow(EventAccess::notFound);
        return EventResponse.from(event, currentUser.optional(httpRequest));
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
        return EventResponse.from(event, userId);
    }

    @Operation(operationId = "updateEvent", summary = "イベントを編集する", description = "主催者だけ。中止・終了したイベントは 409")
    @ApiErrors({400, 403, 404, 409})
    @PutMapping("/events/{id}")
    @Transactional
    public EventResponse update(@PathVariable Long id, @Valid @RequestBody EventRequest request,
                                HttpServletRequest httpRequest) {
        String userId = currentUser.require(httpRequest);
        Event event = access.lockForChange(id, userId);
        event.change(EventInput.check(request, event, Instant.now()));
        return EventResponse.from(event, userId);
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
        return EventResponse.from(event, userId);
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
        return EventResponse.from(event, userId);
    }
}
