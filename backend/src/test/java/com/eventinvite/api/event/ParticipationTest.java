package com.eventinvite.api.event;

import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 参加表明・取り消し・参加者の一覧・マイページ */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ParticipationTest extends EventTestSupport {

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager em;

    private ResultActions join(String id, Cookie token, String code) throws Exception {
        return mockMvc.perform(json(post("/api/events/" + id + "/participation").cookie(token),
                code == null ? Map.of() : Map.of("inviteCode", code)));
    }

    private ResultActions leave(String id, Cookie token) throws Exception {
        return mockMvc.perform(delete("/api/events/" + id + "/participation").cookie(token));
    }

    private static String id(JsonNode event) {
        return event.get("id").asString();
    }

    private List<String> myEvents(Cookie token, String query) throws Exception {
        List<String> titles = new ArrayList<>();
        body(perform(get("/api/me/events?" + query).cookie(token))).get("events")
                .forEach(e -> titles.add(e.get("title").asString()));
        return titles;
    }

    /** イベントが終わったことにする */
    private void finish(String id) {
        em.flush();
        jdbc.update("UPDATE events SET starts_at = ?, ends_at = ? WHERE id = ?",
                Timestamp.from(Instant.now().minusSeconds(7200)), Timestamp.from(Instant.now().minusSeconds(3600)), id);
        em.clear();
    }

    @Test
    void joiningCountsOnceAndCanBeUndone() throws Exception {
        String id = id(create(registerAndLogin(), venue("会")));
        Cookie guest = registerAndLogin();
        join(id, guest, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.joined").value(true)).andExpect(jsonPath("$.participantCount").value(1));
        // 2回押しても1人のまま
        join(id, guest, null).andExpect(status().isOk()).andExpect(jsonPath("$.participantCount").value(1));
        mockMvc.perform(get("/api/events").cookie(guest))
                .andExpect(jsonPath("$.events[0].joined").value(true))
                .andExpect(jsonPath("$.events[0].participantCount").value(1));
        // ほかの人には、人数だけが見える
        mockMvc.perform(get("/api/events")).andExpect(jsonPath("$.events[0].joined").value(false))
                .andExpect(jsonPath("$.events[0].participantCount").value(1));

        leave(id, guest).andExpect(status().isNoContent());
        leave(id, guest).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/events/" + id).cookie(guest))
                .andExpect(jsonPath("$.joined").value(false)).andExpect(jsonPath("$.participantCount").value(0));
    }

    @Test
    void aFullEventRefusesUntilSomeoneLeaves() throws Exception {
        Map<String, Object> params = venue("1人だけ");
        params.put("capacity", 1);
        String id = id(create(registerAndLogin(), params));
        Cookie first = registerAndLogin();
        Cookie second = registerAndLogin();
        join(id, first, null).andExpect(status().isOk());
        join(id, second, null).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("満席になりました"));
        // 満席でも、参加済みの人がもう一度押したときはエラーにしない
        join(id, first, null).andExpect(status().isOk());
        leave(id, first).andExpect(status().isNoContent());
        join(id, second, null).andExpect(status().isOk());
    }

    @Test
    void withoutCapacityAnyoneCanJoin() throws Exception {
        Map<String, Object> params = venue("定員なし");
        params.remove("capacity");
        String id = id(create(registerAndLogin(), params));
        join(id, registerAndLogin(), null).andExpect(status().isOk());
        join(id, registerAndLogin(), null).andExpect(jsonPath("$.participantCount").value(2));
    }

    @Test
    void theHostCannotJoin() throws Exception {
        Cookie host = registerAndLogin();
        join(id(create(host, venue("会"))), host, null).andExpect(status().isConflict());
    }

    @Test
    void cancelledAndFinishedEventsAreClosed() throws Exception {
        Cookie host = registerAndLogin();
        Cookie guest = registerAndLogin();
        String cancelled = id(create(host, venue("中止")));
        join(cancelled, guest, null);
        perform(post("/api/events/" + cancelled + "/cancel").cookie(host));
        leave(cancelled, guest).andExpect(status().isConflict());
        join(cancelled, registerAndLogin(), null).andExpect(status().isConflict());

        String finished = id(create(host, venue("終了")));
        finish(finished);
        join(finished, guest, null).andExpect(status().isConflict());
    }

    @Test
    void joiningAnInviteOnlyEventNeedsTheCode() throws Exception {
        Cookie host = registerAndLogin();
        Cookie guest = registerAndLogin();
        JsonNode event = create(host, inviteOnly("内輪の会"));
        String path = "/api/events/" + id(event);
        String code = event.get("inviteCode").asString();
        join(id(event), guest, null).andExpect(status().isNotFound());
        join(id(event), guest, "wrong").andExpect(status().isNotFound());
        leave(id(event), guest).andExpect(status().isNotFound());
        join(id(event), guest, code).andExpect(status().isOk()).andExpect(jsonPath("$.inviteCode").isEmpty());

        // 参加した人は、リンクが作り直されても見られる。前のリンクでは参加できない
        perform(post(path + "/invite-code").cookie(host));
        mockMvc.perform(get(path).cookie(guest)).andExpect(status().isOk());
        join(id(event), registerAndLogin(), code).andExpect(status().isNotFound());
        // 参加者でも、主催者の操作はできない
        mockMvc.perform(post(path + "/cancel").cookie(guest)).andExpect(status().isForbidden());

        leave(id(event), guest).andExpect(status().isNoContent());
        mockMvc.perform(get(path).cookie(guest)).andExpect(status().isNotFound());
    }

    @Test
    void theOnlineUrlIsShownToParticipants() throws Exception {
        String id = id(create(registerAndLogin(), online("オンライン")));
        Cookie guest = registerAndLogin();
        mockMvc.perform(get("/api/events/" + id).cookie(guest)).andExpect(jsonPath("$.onlineUrl").isEmpty());
        join(id, guest, null).andExpect(jsonPath("$.onlineUrl").value("https://meet.example.com/abc"));
        leave(id, guest);
        mockMvc.perform(get("/api/events/" + id).cookie(guest)).andExpect(jsonPath("$.onlineUrl").isEmpty());
    }

    @Test
    void onlyTheHostSeesWhoJoined() throws Exception {
        Cookie host = registerAndLogin();
        String path = "/api/events/" + id(create(host, venue("会")));
        String name = newName();
        Cookie guest = registerAndLogin(name);
        join(path.substring(path.lastIndexOf('/') + 1), guest, null);
        mockMvc.perform(get(path + "/participants").cookie(host)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].displayName").value("表示名 " + name))
                .andExpect(jsonPath("$[0].email").doesNotExist());
        mockMvc.perform(get(path + "/participants").cookie(guest)).andExpect(status().isForbidden());
    }

    @Test
    void capacityCannotGoBelowTheNumberOfParticipants() throws Exception {
        Cookie host = registerAndLogin();
        String id = id(create(host, venue("会")));
        join(id, registerAndLogin(), null);
        join(id, registerAndLogin(), null);
        Map<String, Object> params = venue("会");
        params.put("capacity", 1);
        mockMvc.perform(json(put("/api/events/" + id).cookie(host), params)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("すでに2人が参加しています。定員は2人以上にしてください"));
        params.put("capacity", 2);
        mockMvc.perform(json(put("/api/events/" + id).cookie(host), params)).andExpect(status().isOk());
    }

    @Test
    void myPageListsJoinedAndHostedEvents() throws Exception {
        Cookie host = registerAndLogin();
        Cookie guest = registerAndLogin();
        JsonNode secret = create(host, inviteOnly("招待制"));
        join(id(secret), guest, secret.get("inviteCode").asString());
        create(host, venue("参加しない会"));
        String old = id(create(host, venue("終わった会")));
        join(old, guest, null);
        finish(old);

        assertEquals(List.of("招待制"), myEvents(guest, "kind=JOINED"));
        assertEquals(List.of("終わった会"), myEvents(guest, "kind=JOINED&past=true"));
        assertEquals(List.of(), myEvents(guest, "kind=HOSTING"));
        assertEquals(List.of("招待制", "参加しない会"), myEvents(host, "kind=HOSTING"));
        assertEquals(List.of("終わった会"), myEvents(host, "kind=HOSTING&past=true"));
    }

    @Test
    void pastEventsArePagedFromTheNewest() throws Exception {
        Cookie guest = registerAndLogin();
        for (int i = 0; i < EventController.CREATES; i++) {
            create(guest, venue("会 " + i));
        }
        em.flush();
        String userId = body(perform(get("/api/auth/me").cookie(guest))).get("id").asString();
        Timestamp start = Timestamp.from(hoursLater(-50));
        Timestamp end = Timestamp.from(hoursLater(-49));
        jdbc.update("UPDATE events SET starts_at = ?, ends_at = ? WHERE host_id = ?", start, end, userId);
        // 同じ時刻のものを、もう1件足して2ページにする
        jdbc.update("INSERT INTO events (host_id, title, description, category, starts_at, ends_at, online, invite_only, created_at)"
                + " VALUES (?, '会 20', '説明', 'OTHER', ?, ?, TRUE, FALSE, ?)", userId, start, end, start);
        em.clear();
        JsonNode first = body(perform(get("/api/me/events?kind=HOSTING&past=true").cookie(guest)));
        assertEquals("会 20", first.get("events").get(0).get("title").asString());
        assertEquals(List.of("会 0"),
                myEvents(guest, "kind=HOSTING&past=true&cursor=" + first.get("nextCursor").asString()));
    }
}
