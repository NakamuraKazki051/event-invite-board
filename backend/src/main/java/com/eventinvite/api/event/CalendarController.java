package com.eventinvite.api.event;

import com.eventinvite.api.auth.CurrentUser;
import com.eventinvite.api.common.ApiErrors;
import com.eventinvite.api.common.ApiException;
import com.eventinvite.api.common.OpenApiConfig;
import com.eventinvite.api.common.PublicApi;
import com.eventinvite.api.event.EventDtos.EventSummary;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;

/** カレンダーの月表示と、カレンダーアプリ用のファイル(.ics) */
@RestController
@RequestMapping("/api")
@Tag(name = OpenApiConfig.TAG_EVENT)
public class CalendarController {

    static final int MONTH_MAX = 500;

    private final EventAccess access;
    private final EventViews views;
    private final CurrentUser currentUser;
    private final String publicUrl;

    public CalendarController(EventAccess access, EventViews views, CurrentUser currentUser,
                              @Value("${app.public-url}") String publicUrl) {
        this.access = access;
        this.views = views;
        this.currentUser = currentUser;
        this.publicUrl = publicUrl;
    }

    @Operation(operationId = "listCalendar", summary = "1か月のイベント",
            description = "日本時間でその月に始まるイベントを、終わったものも含めて開始順に500件まで。"
                    + "公開イベントに、自分が参加・主催する招待制のイベントを足して返す")
    @PublicApi
    @ApiErrors(400)
    @GetMapping("/calendar")
    @Transactional(readOnly = true)
    public List<EventSummary> month(
            @Parameter(description = "2026-12 の形", schema = @Schema(type = "string")) @RequestParam String month,
            @Parameter(description = "true なら、自分が参加・主催するイベントだけ(ログインしていなければ空)")
            @RequestParam(defaultValue = "false") boolean mine,
            HttpServletRequest httpRequest) {
        Instant from;
        Instant to;
        try {
            YearMonth yearMonth = YearMonth.parse(month);
            from = yearMonth.atDay(1).atStartOfDay(EventSearch.JAPAN).toInstant();
            to = yearMonth.plusMonths(1).atDay(1).atStartOfDay(EventSearch.JAPAN).toInstant();
        } catch (DateTimeException e) {
            throw ApiException.badRequest("month は 2026-12 の形にしてください");
        }
        String viewerId = currentUser.optional(httpRequest);
        Specification<Event> inMonth = (event, query, cb) -> cb.and(
                cb.greaterThanOrEqualTo(event.get("startsAt"), from), cb.lessThan(event.get("startsAt"), to));
        Specification<Event> own = viewerId == null
                ? (event, query, cb) -> cb.disjunction()
                : EventSearch.hostedBy(viewerId).or(EventSearch.joinedBy(viewerId));
        Specification<Event> open = (event, query, cb) -> cb.isFalse(event.get("inviteOnly"));
        return views.first(inMonth.and(EventSearch.shown()).and(mine ? own : own.or(open.and(EventSearch.notHiddenFrom(viewerId)))),
                MONTH_MAX, viewerId);
    }

    @Operation(operationId = "getEventIcs", summary = "カレンダーアプリ用のファイル(.ics)",
            description = "オンラインの参加URLは、主催者と参加している人のファイルにだけ入る")
    @ApiResponse(responseCode = "200", description = ".ics のファイル",
            content = @Content(mediaType = "text/calendar", schema = @Schema(type = "string")))
    @PublicApi
    @ApiErrors(404)
    @GetMapping("/events/{id}/calendar.ics")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> ics(@PathVariable Long id,
                                      @Parameter(description = "招待リンクから見ているときのコード") @RequestParam(required = false) String inviteCode,
                                      HttpServletRequest httpRequest) {
        String viewerId = currentUser.optional(httpRequest);
        Event event = access.visible(id, viewerId, inviteCode);
        boolean member = views.response(event, viewerId).onlineUrl() != null;
        // 招待リンクから来た人には、後で開けるように招待リンクの方を入れる
        String page = event.isInviteOnly() && inviteCode != null && !member ? "/invite/" + event.getInviteCode() : "/events/" + id;
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "calendar", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"event-" + id + ".ics\"")
                .header("X-Content-Type-Options", "nosniff")
                .body(ICalendar.of(event, publicUrl + page, member, Instant.now()).getBytes(StandardCharsets.UTF_8));
    }
}
