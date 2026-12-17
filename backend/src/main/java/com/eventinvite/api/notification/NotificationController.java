package com.eventinvite.api.notification;

import com.eventinvite.api.auth.CurrentUser;
import com.eventinvite.api.common.Admins;
import com.eventinvite.api.common.ApiErrors;
import com.eventinvite.api.common.OpenApiConfig;
import com.eventinvite.api.report.ReportRepository;
import com.eventinvite.api.user.UserDtos.PublicUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Limit;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

/** 自分への通知 */
@RestController
@RequestMapping("/api/me/notifications")
@Tag(name = OpenApiConfig.TAG_NOTIFICATION)
public class NotificationController {

    static final int PAGE_SIZE = 30;

    private final NotificationRepository notifications;
    private final ReportRepository reports;
    private final Admins admins;
    private final CurrentUser currentUser;

    public NotificationController(NotificationRepository notifications, ReportRepository reports, Admins admins,
                                  CurrentUser currentUser) {
        this.notifications = notifications;
        this.reports = reports;
        this.admins = admins;
        this.currentUser = currentUser;
    }

    public record NotificationResponse(String id, Notification.Kind kind, String eventId, String eventTitle,
                                       @Schema(types = {"string", "null"}, description = "参加・コメントをした人の表示名。ほかの通知では null")
                                       String actorName,
                                       Instant createdAt, boolean read) {
        static NotificationResponse from(Notification n) {
            return new NotificationResponse(n.getId().toString(), n.getKind(), n.getEvent().getId().toString(),
                    n.getEvent().getTitle(), n.getActor() == null ? null : PublicUser.from(n.getActor()).displayName(),
                    n.getCreatedAt(), n.isRead());
        }
    }

    public record NotificationPage(@Schema(description = "新しい順") List<NotificationResponse> notifications,
                                   @Schema(types = {"string", "null"}, description = "続きを読むときに cursor に渡す値。無ければ null")
                                   String nextCursor) {
    }

    public record UnreadCount(long count,
                              @Schema(types = {"integer", "null"}, description = "管理者にだけ、まだ対応していない通報の数。ほかの人には null")
                              Long openReports) {
    }

    /** upTo は、画面に出した中で一番新しい通知の id */
    public record MarkReadRequest(long upTo) {
    }

    @Operation(operationId = "listNotifications", summary = "通知の一覧", description = "新しい順に30件ずつ。90日で消える")
    @ApiErrors(400)
    @GetMapping
    @Transactional(readOnly = true)
    public NotificationPage list(@Parameter(description = "前のページの nextCursor") @RequestParam(required = false) Long cursor,
                                 HttpServletRequest httpRequest) {
        // 続きがあるか分かるよう、1件多く読む
        List<Notification> found = notifications.findPage(currentUser.require(httpRequest),
                cursor == null ? Long.MAX_VALUE : cursor, Limit.of(PAGE_SIZE + 1));
        List<Notification> page = found.subList(0, Math.min(found.size(), PAGE_SIZE));
        return new NotificationPage(page.stream().map(NotificationResponse::from).toList(),
                found.size() > PAGE_SIZE ? page.getLast().getId().toString() : null);
    }

    @Operation(operationId = "countUnreadNotifications", summary = "未読の通知の数")
    @GetMapping("/unread-count")
    @Transactional(readOnly = true)
    public UnreadCount unreadCount(HttpServletRequest httpRequest) {
        String userId = currentUser.require(httpRequest);
        return new UnreadCount(notifications.countUnread(userId), admins.isAdmin(userId) ? reports.countOpen() : null);
    }

    @Operation(operationId = "markNotificationsRead", summary = "upTo までの通知を読んだことにする")
    @ApiErrors(400)
    @PostMapping("/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void markRead(@Valid @RequestBody MarkReadRequest request, HttpServletRequest httpRequest) {
        notifications.markRead(currentUser.require(httpRequest), request.upTo(), Instant.now());
    }
}
