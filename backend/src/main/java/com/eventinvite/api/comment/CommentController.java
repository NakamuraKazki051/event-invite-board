package com.eventinvite.api.comment;

import com.eventinvite.api.auth.CurrentUser;
import com.eventinvite.api.comment.CommentDtos.CommentPage;
import com.eventinvite.api.comment.CommentDtos.CommentRequest;
import com.eventinvite.api.comment.CommentDtos.CommentResponse;
import com.eventinvite.api.common.ApiErrors;
import com.eventinvite.api.common.ApiException;
import com.eventinvite.api.common.OpenApiConfig;
import com.eventinvite.api.common.PublicApi;
import com.eventinvite.api.common.RateLimiter;
import com.eventinvite.api.event.Event;
import com.eventinvite.api.event.EventAccess;
import com.eventinvite.api.notification.Notification;
import com.eventinvite.api.notification.Notifier;
import com.eventinvite.api.user.User;
import com.eventinvite.api.user.UserRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Limit;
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

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/** イベントのコメント */
@RestController
@RequestMapping("/api")
@Tag(name = OpenApiConfig.TAG_COMMENT)
public class CommentController {

    static final int PAGE_SIZE = 30;
    static final int POSTS = 20;
    private static final Duration POST_WINDOW = Duration.ofMinutes(5);

    private final CommentRepository comments;
    private final EventAccess access;
    private final UserRepository users;
    private final Notifier notifier;
    private final CurrentUser currentUser;
    private final RateLimiter rateLimiter;

    public CommentController(CommentRepository comments, EventAccess access, UserRepository users,
                             Notifier notifier, CurrentUser currentUser, RateLimiter rateLimiter) {
        this.comments = comments;
        this.access = access;
        this.users = users;
        this.notifier = notifier;
        this.currentUser = currentUser;
        this.rateLimiter = rateLimiter;
    }

    @Operation(operationId = "listComments", summary = "コメントの一覧",
            description = "新しい順に30件ずつ。自分がブロック・ミュートしている人のコメントは除く。イベントを見られない人には 404")
    @PublicApi
    @ApiErrors({400, 404})
    @GetMapping("/events/{id}/comments")
    @Transactional(readOnly = true)
    public CommentPage list(@PathVariable Long id,
                            @Parameter(description = "招待リンクから見ているときのコード") @RequestParam(required = false) String inviteCode,
                            @Parameter(description = "前のページの nextCursor") @RequestParam(required = false) Long cursor,
                            HttpServletRequest httpRequest) {
        String viewerId = currentUser.optional(httpRequest);
        String hostId = access.visible(id, viewerId, inviteCode).getHost().getId();
        // 続きがあるか分かるよう、1件多く読む
        List<Comment> found = comments.findPage(id, cursor == null ? Long.MAX_VALUE : cursor, viewerId,
                Limit.of(PAGE_SIZE + 1));
        List<Comment> page = found.subList(0, Math.min(found.size(), PAGE_SIZE));
        return new CommentPage(page.stream().map(c -> CommentResponse.from(c, hostId, viewerId)).toList(),
                found.size() > PAGE_SIZE ? page.getLast().getId().toString() : null);
    }

    @Operation(operationId = "createComment", summary = "コメントを書く",
            description = "500文字まで。主催者にブロックされていれば 403。5分に20回まで")
    @ApiErrors({400, 403, 404, 429})
    @PostMapping("/events/{id}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public CommentResponse create(@PathVariable Long id, @Valid @RequestBody CommentRequest request,
                                  HttpServletRequest httpRequest) {
        String userId = currentUser.require(httpRequest);
        Event event = access.visible(id, userId, request.inviteCode());
        access.requireNotBlocked(event, userId);
        if (!rateLimiter.tryAcquire("comment:" + userId, POSTS, POST_WINDOW)) {
            throw ApiException.tooManyRequests("コメントの回数が多すぎます。少し待ってからもう一度お試しください");
        }
        User user = users.findById(userId).orElseThrow();
        Comment comment = comments.save(new Comment(event, user, request.body().strip(), Instant.now()));
        notifier.toHost(event, Notification.Kind.COMMENTED, user);
        return CommentResponse.from(comment, event.getHost().getId(), userId);
    }

    @Operation(operationId = "deleteComment", summary = "自分のコメントを削除する")
    @ApiErrors(404)
    @DeleteMapping("/comments/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void delete(@PathVariable Long id, HttpServletRequest httpRequest) {
        if (comments.deleteOwn(id, currentUser.require(httpRequest)) == 0) {
            throw ApiException.notFound("コメントが見つかりません");
        }
    }
}
