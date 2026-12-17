package com.eventinvite.api.event;

import com.eventinvite.api.auth.CurrentUser;
import com.eventinvite.api.common.ApiErrors;
import com.eventinvite.api.common.ApiException;
import com.eventinvite.api.common.OpenApiConfig;
import com.eventinvite.api.user.UserRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Set;

/** 「気になる」を付ける・外す。一覧はマイページ(ParticipationController の listMyEvents) */
@RestController
@RequestMapping("/api/events/{id}/bookmark")
@Tag(name = OpenApiConfig.TAG_PARTICIPATION)
public class BookmarkController {

    private final BookmarkRepository bookmarks;
    private final EventAccess access;
    private final UserRepository users;
    private final CurrentUser currentUser;

    public BookmarkController(BookmarkRepository bookmarks, EventAccess access, UserRepository users,
                              CurrentUser currentUser) {
        this.bookmarks = bookmarks;
        this.access = access;
        this.users = users;
        this.currentUser = currentUser;
    }

    @Operation(operationId = "addBookmark", summary = "イベントを「気になる」に入れる",
            description = "公開イベントだけ(招待制は、招待リンクが無いと後で見られないので 409)。もう入っていれば何もしない")
    @ApiErrors({404, 409})
    @PutMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void add(@PathVariable Long id, HttpServletRequest httpRequest) {
        String userId = currentUser.require(httpRequest);
        Event event = access.visible(id, userId);
        if (event.isInviteOnly()) {
            throw ApiException.conflict("招待制のイベントは「気になる」に入れられません");
        }
        // 同時に2回押されても1つになるよう、自分の行をロックしてから確かめる
        var user = users.findByIdForUpdate(userId).orElseThrow();
        if (bookmarks.findBookmarkedEventIds(userId, Set.of(id)).isEmpty()) {
            bookmarks.saveAndFlush(new Bookmark(event, user, Instant.now()));
        }
    }

    @Operation(operationId = "removeBookmark", summary = "イベントを「気になる」から外す")
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void remove(@PathVariable Long id, HttpServletRequest httpRequest) {
        bookmarks.deleteByEventAndUser(id, currentUser.require(httpRequest));
    }
}
