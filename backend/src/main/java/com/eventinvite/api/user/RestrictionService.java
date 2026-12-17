package com.eventinvite.api.user;

import com.eventinvite.api.common.ApiException;
import com.eventinvite.api.event.ParticipationRepository;
import com.eventinvite.api.event.WaitlistRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class RestrictionService {

    private final RestrictionRepository restrictions;
    private final ParticipationRepository participations;
    private final WaitlistRepository waitlist;
    private final UserRepository users;

    public RestrictionService(RestrictionRepository restrictions, ParticipationRepository participations,
                              WaitlistRepository waitlist, UserRepository users) {
        this.restrictions = restrictions;
        this.participations = participations;
        this.waitlist = waitlist;
        this.users = users;
    }

    /** 席が空いたイベントを返す。確定したあとに、呼んだ側がキャンセル待ちの人を繰り上げる */
    @Transactional
    public List<Long> add(String ownerId, String targetId, Restriction.Kind kind) {
        User target = users.findById(targetId).orElseThrow(() -> ApiException.notFound("ユーザーが見つかりません"));
        // 同時に2回押されても1つになるよう、自分の行をロックしてから確かめる
        User owner = users.findByIdForUpdate(ownerId).orElseThrow();
        Instant now = Instant.now();
        if (!restrictions.exists(ownerId, targetId, kind)) {
            restrictions.saveAndFlush(new Restriction(owner, target, kind, now));
        }
        if (kind != Restriction.Kind.BLOCK) {
            return List.of();
        }
        List<Long> freed = participations.findUpcomingEventIds(targetId, now);
        participations.removeFromUpcomingEvents(ownerId, targetId, now);
        waitlist.removeFromUpcomingEvents(ownerId, targetId, now);
        return freed;
    }
}
