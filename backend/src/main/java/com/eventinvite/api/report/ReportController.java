package com.eventinvite.api.report;

import com.eventinvite.api.auth.CurrentUser;
import com.eventinvite.api.comment.Comment;
import com.eventinvite.api.comment.CommentRepository;
import com.eventinvite.api.common.ApiErrors;
import com.eventinvite.api.common.ApiException;
import com.eventinvite.api.common.OpenApiConfig;
import com.eventinvite.api.common.RateLimiter;
import com.eventinvite.api.event.Event;
import com.eventinvite.api.event.EventAccess;
import com.eventinvite.api.user.User;
import com.eventinvite.api.user.UserRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/** 通報する */
@RestController
@RequestMapping("/api/reports")
@Tag(name = OpenApiConfig.TAG_REPORT)
public class ReportController {

    static final int REPORTS = 20;
    private static final Duration WINDOW = Duration.ofHours(1);

    private final ReportRepository reports;
    private final CommentRepository comments;
    private final EventAccess access;
    private final UserRepository users;
    private final CurrentUser currentUser;
    private final RateLimiter rateLimiter;

    public ReportController(ReportRepository reports, CommentRepository comments, EventAccess access,
                            UserRepository users, CurrentUser currentUser, RateLimiter rateLimiter) {
        this.reports = reports;
        this.comments = comments;
        this.access = access;
        this.users = users;
        this.currentUser = currentUser;
        this.rateLimiter = rateLimiter;
    }

    public record ReportRequest(
            @NotNull(message = "通報するイベントを指定してください") Long eventId,
            @Schema(description = "コメントを通報するときだけ入れる") Long commentId,
            @Schema(description = "招待リンクから見ているときのコード") String inviteCode,
            @NotNull(message = "理由を選んでください") Report.Reason reason,
            @Size(max = Report.DETAIL_MAX, message = "くわしい内容は500文字以内で入力してください") String detail) {
    }

    @Operation(operationId = "createReport", summary = "イベントかコメントを通報する",
            description = "相手には知らせない。同じものをもう通報していれば何もしない。1時間に20回まで")
    @ApiErrors({400, 404, 429})
    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void create(@Valid @RequestBody ReportRequest request, HttpServletRequest httpRequest) {
        String userId = currentUser.require(httpRequest);
        Event event = access.visible(request.eventId(), userId, request.inviteCode());
        Comment comment = request.commentId() == null ? null : comments.findById(request.commentId())
                .filter(c -> c.getEvent().getId().equals(event.getId()) && !c.isHidden())
                .orElseThrow(() -> ApiException.notFound("コメントが見つかりません"));
        User author = comment == null ? event.getHost() : comment.getUser();
        if (author.getId().equals(userId)) {
            throw ApiException.badRequest("自分のものは通報できません");
        }
        if (!rateLimiter.tryAcquire("report:" + userId, REPORTS, WINDOW)) {
            throw ApiException.tooManyRequests("通報の回数が多すぎます。1時間ほど待ってからもう一度お試しください");
        }
        User reporter = users.findById(userId).orElseThrow();
        if (reports.findOpen(userId, event.getId()).stream().noneMatch(r -> Objects.equals(r.getComment(), comment))) {
            String detail = request.detail() == null || request.detail().isBlank() ? null : request.detail().strip();
            reports.save(new Report(reporter, event, comment, request.reason(), detail, Instant.now()));
        }
    }
}
