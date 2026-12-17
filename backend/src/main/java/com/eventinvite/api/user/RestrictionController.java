package com.eventinvite.api.user;

import com.eventinvite.api.auth.CurrentUser;
import com.eventinvite.api.common.ApiErrors;
import com.eventinvite.api.common.ApiException;
import com.eventinvite.api.common.OpenApiConfig;
import com.eventinvite.api.event.Waitlist;
import com.eventinvite.api.user.UserDtos.PublicUser;
import com.eventinvite.api.user.UserDtos.Restrictions;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** ブロックとミュート */
@RestController
@RequestMapping("/api/me/restrictions")
@Tag(name = OpenApiConfig.TAG_ME)
public class RestrictionController {

    private final RestrictionRepository restrictions;
    private final RestrictionService service;
    private final Waitlist waitlist;
    private final CurrentUser currentUser;

    public RestrictionController(RestrictionRepository restrictions, RestrictionService service, Waitlist waitlist,
                                 CurrentUser currentUser) {
        this.restrictions = restrictions;
        this.service = service;
        this.waitlist = waitlist;
        this.currentUser = currentUser;
    }

    @Operation(operationId = "listRestrictions", summary = "ブロック・ミュートしている人")
    @GetMapping
    @Transactional(readOnly = true)
    public Restrictions list(HttpServletRequest httpRequest) {
        List<Restriction> all = restrictions.findByOwner(currentUser.require(httpRequest));
        return new Restrictions(targets(all, Restriction.Kind.BLOCK), targets(all, Restriction.Kind.MUTE));
    }

    private static List<PublicUser> targets(List<Restriction> all, Restriction.Kind kind) {
        return all.stream().filter(r -> r.getKind() == kind).map(r -> PublicUser.from(r.getTarget())).toList();
    }

    @Operation(operationId = "addRestriction", summary = "ブロック・ミュートする",
            description = "相手には知らせない。BLOCK では、相手をこれからの自分のイベントの参加者からも外す。もうしていれば何もしない")
    @ApiErrors({400, 404})
    @PutMapping("/{kind}/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void add(@PathVariable Restriction.Kind kind, @PathVariable String userId, HttpServletRequest httpRequest) {
        String ownerId = currentUser.require(httpRequest);
        if (ownerId.equals(userId)) {
            throw ApiException.badRequest("自分自身は選べません");
        }
        // 確定してから、空いた席にキャンセル待ちの人を繰り上げる
        service.add(ownerId, userId, kind).forEach(waitlist::fill);
    }

    @Operation(operationId = "removeRestriction", summary = "ブロック・ミュートを解除する",
            description = "ブロックで外れた参加は、元に戻らない")
    @ApiErrors(400)
    @DeleteMapping("/{kind}/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void remove(@PathVariable Restriction.Kind kind, @PathVariable String userId, HttpServletRequest httpRequest) {
        restrictions.remove(currentUser.require(httpRequest), userId, kind);
    }
}
