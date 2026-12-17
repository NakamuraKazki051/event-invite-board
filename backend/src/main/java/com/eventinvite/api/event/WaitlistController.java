package com.eventinvite.api.event;

import com.eventinvite.api.auth.CurrentUser;
import com.eventinvite.api.common.ApiErrors;
import com.eventinvite.api.common.ApiException;
import com.eventinvite.api.common.OpenApiConfig;
import com.eventinvite.api.event.EventDtos.EventResponse;
import com.eventinvite.api.event.EventDtos.JoinRequest;
import com.eventinvite.api.user.UserRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/** キャンセル待ちの申し込みと取りやめ */
@RestController
@RequestMapping("/api/events/{id}/waitlist")
@Tag(name = OpenApiConfig.TAG_PARTICIPATION)
public class WaitlistController {

    private final WaitlistRepository entries;
    private final Waitlist waitlist;
    private final ParticipationRepository participations;
    private final EventAccess access;
    private final EventViews views;
    private final UserRepository users;
    private final CurrentUser currentUser;

    public WaitlistController(WaitlistRepository entries, Waitlist waitlist, ParticipationRepository participations,
                              EventAccess access, EventViews views, UserRepository users, CurrentUser currentUser) {
        this.entries = entries;
        this.waitlist = waitlist;
        this.participations = participations;
        this.access = access;
        this.views = views;
        this.users = users;
        this.currentUser = currentUser;
    }

    @Operation(operationId = "joinWaitlist", summary = "キャンセル待ちをする",
            description = "満席のときだけ(空いていれば 409)。席が空くと、申し込んだ順に自動で参加になり、通知が届く。"
                    + "もう待っているか参加していれば、そのまま 200")
    @ApiErrors({403, 404, 409})
    @PostMapping
    @Transactional
    public EventResponse join(@PathVariable Long id, @Valid @RequestBody JoinRequest request,
                              HttpServletRequest httpRequest) {
        String userId = currentUser.require(httpRequest);
        // 参加と同じく、必ず最初にイベントの行をロックする
        Event event = access.lockForParticipation(id, userId, request.inviteCode());
        if (event.isHostedBy(userId)) {
            throw ApiException.conflict("自分が主催するイベントです");
        }
        access.requireNotBlocked(event, userId);
        waitlist.fillLocked(event);
        if (!participations.isJoined(id, userId) && !entries.isWaiting(id, userId)) {
            if (event.getCapacity() == null || participations.countByEvent(id) < event.getCapacity()) {
                throw ApiException.conflict("席が空きました。そのまま参加できます");
            }
            entries.saveAndFlush(new WaitlistEntry(event, users.findById(userId).orElseThrow(), Instant.now()));
        }
        return views.response(event, userId);
    }

    @Operation(operationId = "leaveWaitlist", summary = "キャンセル待ちをやめる", description = "待っていなければ何もしない")
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void leave(@PathVariable Long id, HttpServletRequest httpRequest) {
        entries.deleteByEventAndUser(id, currentUser.require(httpRequest));
    }
}
