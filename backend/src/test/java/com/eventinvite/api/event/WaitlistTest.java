package com.eventinvite.api.event;

import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** キャンセル待ちと、空いた席への繰り上げ */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WaitlistTest extends EventTestSupport {

    @Autowired
    private EntityManager em;

    private Cookie host;
    private Cookie joined;
    private Cookie first;
    private Cookie second;
    private Map<String, Object> params;
    private String path;

    /** 定員1人に joined が参加し、first、second の順に待っている */
    @BeforeEach
    void fullEvent() throws Exception {
        host = registerAndLogin();
        joined = registerAndLogin();
        first = registerAndLogin();
        second = registerAndLogin();
        params = venue("人気の会");
        params.put("capacity", 1);
        path = "/api/events/" + create(host, params).get("id").asString();
        apply("/waitlist", first).andExpect(status().isConflict());
        apply("/participation", joined).andExpect(status().isOk());
        apply("/waitlist", first).andExpect(status().isOk()).andExpect(jsonPath("$.waitlistPosition").value(1));
        apply("/waitlist", second).andExpect(status().isOk()).andExpect(jsonPath("$.waitlistPosition").value(2));
    }

    private ResultActions apply(String action, Cookie token) throws Exception {
        return mockMvc.perform(json(post(path + action).cookie(token), Map.of()));
    }

    private JsonNode event(Cookie token) throws Exception {
        return body(perform(get(path).cookie(token)));
    }

    private void expect(Cookie token, boolean isJoined, boolean isWaiting) throws Exception {
        JsonNode event = event(token);
        assertEquals(isJoined, event.get("joined").asBoolean());
        assertEquals(isWaiting, event.get("waiting").asBoolean());
    }

    private String idOf(Cookie token) throws Exception {
        return body(perform(get("/api/auth/me").cookie(token))).get("id").asString();
    }

    @Test
    void theFirstInLineGetsTheFreedSeat() throws Exception {
        apply("/waitlist", first).andExpect(status().isOk()).andExpect(jsonPath("$.waitlistCount").value(2));
        apply("/waitlist", host).andExpect(status().isConflict());
        perform(delete(path + "/participation").cookie(joined));
        expect(first, true, false);
        expect(second, false, true);
        mockMvc.perform(get("/api/me/notifications").cookie(first))
                .andExpect(jsonPath("$.notifications[0].kind").value("PROMOTED"));
        // 席は埋まったままなので、後から来た人は追い越せない
        apply("/participation", joined).andExpect(status().isConflict());
    }

    @Test
    void thoseWhoGiveUpAreSkipped() throws Exception {
        mockMvc.perform(delete(path + "/waitlist").cookie(first)).andExpect(status().isNoContent());
        perform(delete(path + "/participation").cookie(joined));
        expect(first, false, false);
        expect(second, true, false);
    }

    @Test
    void moreSeatsMoveUpAsManyPeople() throws Exception {
        params.put("capacity", 2);
        mockMvc.perform(json(put(path).cookie(host), params)).andExpect(jsonPath("$.participantCount").value(2));
        expect(first, true, false);
        expect(second, false, true);
        params.remove("capacity");
        mockMvc.perform(json(put(path).cookie(host), params)).andExpect(jsonPath("$.waitlistCount").value(0));
        expect(second, true, false);
    }

    @Test
    void blockingOrDeletingTheParticipantFreesTheSeat() throws Exception {
        // 待っている first をブロックすると列から外れ、参加している joined を外すと second が入る
        perform(put("/api/me/restrictions/BLOCK/" + idOf(first)).cookie(host));
        expect(first, false, false);
        perform(put("/api/me/restrictions/BLOCK/" + idOf(joined)).cookie(host));
        expect(second, true, false);

        Cookie last = registerAndLogin();
        apply("/waitlist", last).andExpect(status().isOk());
        em.flush();
        em.clear();
        mockMvc.perform(json(delete("/api/users/me").cookie(second), Map.of("password", PASSWORD)))
                .andExpect(status().isNoContent());
        em.clear();
        expect(last, true, false);
    }

    @Test
    void waitingEventsAreOnMyPageAndCancellationIsTold() throws Exception {
        String events = "/api/me/events?kind=JOINED";
        mockMvc.perform(get(events).cookie(first)).andExpect(jsonPath("$.events[0].waiting").value(true));
        perform(post(path + "/cancel").cookie(host));
        JsonNode notifications = body(perform(get("/api/me/notifications").cookie(first))).get("notifications");
        assertEquals("EVENT_CANCELLED", notifications.get(0).get("kind").asString());
        apply("/waitlist", second).andExpect(status().isConflict());
    }

    @Test
    void waitingPeopleCanSeeAnInviteOnlyEvent() throws Exception {
        params.put("inviteOnly", true);
        mockMvc.perform(json(put(path).cookie(host), params)).andExpect(status().isOk());
        assertTrue(event(first).get("waiting").asBoolean());
        mockMvc.perform(get(path).cookie(registerAndLogin())).andExpect(status().isNotFound());
    }
}
