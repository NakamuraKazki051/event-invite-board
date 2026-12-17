package com.eventinvite.api.report;

import com.eventinvite.api.auth.CurrentUser;
import com.eventinvite.api.comment.Comment;
import com.eventinvite.api.comment.CommentRepository;
import com.eventinvite.api.common.Admins;
import com.eventinvite.api.common.ApiErrors;
import com.eventinvite.api.common.ApiException;
import com.eventinvite.api.common.OpenApiConfig;
import com.eventinvite.api.event.Event;
import com.eventinvite.api.event.EventRepository;
import com.eventinvite.api.event.Waitlist;
import com.eventinvite.api.notification.Notification;
import com.eventinvite.api.notification.Notifier;
import com.eventinvite.api.user.UserDtos.PublicUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.Limit;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;

/** 管理者だけの操作。管理者でない人には、どれも 404 */
@RestController
@RequestMapping("/api/admin")
@Tag(name = OpenApiConfig.TAG_REPORT)
public class AdminController {

    static final int PAGE_SIZE = 30;

    private final ReportRepository reports;
    private final EventRepository events;
    private final CommentRepository comments;
    private final Notifier notifier;
    private final Waitlist waitlist;
    private final Admins admins;
    private final CurrentUser currentUser;
    private final TransactionTemplate transaction;

    public AdminController(ReportRepository reports, EventRepository events, CommentRepository comments,
                           Notifier notifier, Waitlist waitlist, Admins admins, CurrentUser currentUser,
                           TransactionTemplate transaction) {
        this.reports = reports;
        this.events = events;
        this.comments = comments;
        this.notifier = notifier;
        this.waitlist = waitlist;
        this.admins = admins;
        this.currentUser = currentUser;
        this.transaction = transaction;
    }

    public record ReportResponse(String id, Report.Reason reason,
                                 @Schema(types = {"string", "null"}) String detail,
                                 Instant createdAt, boolean handled, PublicUser reporter,
                                 String eventId, String eventTitle,
                                 @Schema(types = {"string", "null"}, description = "イベントへの通報なら null") String commentId,
                                 @Schema(description = "通報されたコメントの文か、イベントの説明") String body,
                                 @Schema(description = "通報されたものを書いた人") PublicUser author,
                                 @Schema(description = "もう非表示にしてあるか") boolean hidden) {
        static ReportResponse from(Report r) {
            Event event = r.getEvent();
            Comment comment = r.getComment();
            return new ReportResponse(r.getId().toString(), r.getReason(), r.getDetail(), r.getCreatedAt(), r.isHandled(),
                    PublicUser.from(r.getReporter()), event.getId().toString(), event.getTitle(),
                    comment == null ? null : comment.getId().toString(),
                    comment == null ? event.getDescription() : comment.getBody(),
                    PublicUser.from(comment == null ? event.getHost() : comment.getUser()),
                    comment == null ? event.isHidden() : comment.isHidden());
        }
    }

    public record ReportPage(@Schema(description = "新しい順") List<ReportResponse> reports,
                             @Schema(types = {"string", "null"}, description = "続きを読むときに cursor に渡す値。無ければ null")
                             String nextCursor) {
    }

    @Operation(operationId = "listReports", summary = "通報の一覧", description = "管理者だけ。新しい順に30件ずつ")
    @ApiErrors({400, 404})
    @GetMapping("/reports")
    @Transactional(readOnly = true)
    public ReportPage list(@Parameter(description = "true なら対応済みのもの") @RequestParam(defaultValue = "false") boolean handled,
                           @Parameter(description = "前のページの nextCursor") @RequestParam(required = false) Long cursor,
                           HttpServletRequest httpRequest) {
        requireAdmin(httpRequest);
        List<Report> found = reports.findPage(cursor == null ? Long.MAX_VALUE : cursor, handled, Limit.of(PAGE_SIZE + 1));
        List<Report> page = found.subList(0, Math.min(found.size(), PAGE_SIZE));
        return new ReportPage(page.stream().map(ReportResponse::from).toList(),
                found.size() > PAGE_SIZE ? page.getLast().getId().toString() : null);
    }

    @Operation(operationId = "handleReport", summary = "通報を対応済みにする", description = "管理者だけ。非表示にはしない")
    @ApiErrors(404)
    @PostMapping("/reports/{id}/handled")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void handle(@PathVariable Long id, HttpServletRequest httpRequest) {
        requireAdmin(httpRequest);
        reports.markHandled(id, Instant.now());
    }

    @Operation(operationId = "hideEvent", summary = "イベントを非表示にする",
            description = "管理者だけ。主催者と管理者以外には見えなくなる。主催者に通知し、このイベントへの通報を対応済みにする")
    @ApiErrors(404)
    @PutMapping("/events/{id}/hidden")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void hideEvent(@PathVariable Long id, HttpServletRequest httpRequest) {
        changeEvent(id, httpRequest, event -> {
            Instant now = Instant.now();
            if (!event.isHidden()) {
                event.setHiddenAt(now);
                notifier.toUser(event, Notification.Kind.EVENT_HIDDEN, event.getHost());
            }
            reports.markEventHandled(id, now);
        });
    }

    @Operation(operationId = "showEvent", summary = "イベントの非表示をやめる", description = "管理者だけ")
    @ApiErrors(404)
    @DeleteMapping("/events/{id}/hidden")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void showEvent(@PathVariable Long id, HttpServletRequest httpRequest) {
        changeEvent(id, httpRequest, event -> {
            event.setHiddenAt(null);
            // 非表示の間に空いた席があれば、待っている人を繰り上げる
            waitlist.fillLocked(event);
        });
    }

    @Operation(operationId = "hideComment", summary = "コメントを非表示にする",
            description = "管理者だけ。誰にも見えなくなる。このコメントへの通報を対応済みにする")
    @ApiErrors(404)
    @PutMapping("/comments/{id}/hidden")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void hideComment(@PathVariable Long id, HttpServletRequest httpRequest) {
        requireAdmin(httpRequest);
        Instant now = Instant.now();
        findComment(id).setHiddenAt(now);
        reports.markCommentHandled(id, now);
    }

    @Operation(operationId = "showComment", summary = "コメントの非表示をやめる", description = "管理者だけ")
    @ApiErrors(404)
    @DeleteMapping("/comments/{id}/hidden")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void showComment(@PathVariable Long id, HttpServletRequest httpRequest) {
        requireAdmin(httpRequest);
        findComment(id).setHiddenAt(null);
    }

    private void requireAdmin(HttpServletRequest httpRequest) {
        admins.require(currentUser.require(httpRequest));
    }

    /** 管理者かは先に確かめ、トランザクションはイベントの行のロックから始める(人数を正しく数えるため) */
    private void changeEvent(Long id, HttpServletRequest httpRequest, Consumer<Event> change) {
        requireAdmin(httpRequest);
        transaction.executeWithoutResult(status -> change.accept(events.findByIdForUpdate(id)
                .orElseThrow(() -> ApiException.notFound("イベントが見つかりません"))));
    }

    private Comment findComment(Long id) {
        return comments.findById(id).orElseThrow(() -> ApiException.notFound("コメントが見つかりません"));
    }
}
