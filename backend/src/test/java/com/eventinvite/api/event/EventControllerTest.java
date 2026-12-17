package com.eventinvite.api.event;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** イベントの投稿・編集・中止と、招待リンク */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class EventControllerTest extends EventTestSupport {

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private jakarta.persistence.EntityManager em;

    /** イベントが終わったことにする */
    private void finish(String id) {
        em.flush();
        jdbc.update("UPDATE events SET starts_at = ?, ends_at = ? WHERE id = ?",
                Timestamp.from(Instant.now().minusSeconds(7200)), Timestamp.from(Instant.now().minusSeconds(3600)), id);
        em.clear();
    }

    @Test
    void aPublicEventIsVisibleToGuests() throws Exception {
        Cookie host = registerAndLogin();
        JsonNode event = create(host, venue("もくもく会"));
        assertTrue(event.get("hosting").asBoolean());
        assertTrue(event.get("inviteCode").isNull());

        mockMvc.perform(get("/api/events/" + event.get("id").asString())).andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("もくもく会"))
                .andExpect(jsonPath("$.place").value("渋谷区 青葉ビル"))
                .andExpect(jsonPath("$.hosting").value(false))
                .andExpect(jsonPath("$.host.displayName").isNotEmpty())
                // 主催者のメールアドレスは、ほかの人に見せない
                .andExpect(jsonPath("$.host.email").doesNotExist());
    }

    @Test
    void theOnlineUrlIsShownOnlyToTheHost() throws Exception {
        Cookie host = registerAndLogin();
        JsonNode event = create(host, online("オンライン勉強会"));
        assertEquals("https://meet.example.com/abc", event.get("onlineUrl").asString());
        // オンラインなら、会場の入力は捨てる
        assertTrue(event.get("place").isNull());

        String path = "/api/events/" + event.get("id").asString();
        mockMvc.perform(get(path)).andExpect(jsonPath("$.online").value(true)).andExpect(jsonPath("$.onlineUrl").isEmpty());
        mockMvc.perform(get(path).cookie(registerAndLogin())).andExpect(jsonPath("$.onlineUrl").isEmpty());
    }

    @Test
    void anInviteOnlyEventIsHiddenWithoutTheLink() throws Exception {
        Cookie host = registerAndLogin();
        Cookie other = registerAndLogin();
        JsonNode event = create(host, inviteOnly("内輪の会"));
        String path = "/api/events/" + event.get("id").asString();
        String code = event.get("inviteCode").asString();
        assertTrue(code.matches("[a-z2-9]{32}"), code);

        // 主催者は ID で見られる。ほかの人には、無いイベントと同じ応答にする
        mockMvc.perform(get(path).cookie(host)).andExpect(status().isOk());
        String missing = perform(get("/api/events/999999999")).getResponse().getContentAsString();
        for (var request : new org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder[]{
                get(path), get(path).cookie(other)}) {
            var response = perform(request).getResponse();
            assertEquals(404, response.getStatus());
            assertEquals(objectMapper.readTree(missing).get("message"),
                    objectMapper.readTree(response.getContentAsString()).get("message"));
        }
        mockMvc.perform(json(put(path).cookie(other), inviteOnly("乗っ取り"))).andExpect(status().isNotFound());
        mockMvc.perform(post(path + "/cancel").cookie(other)).andExpect(status().isNotFound());

        // リンクを知っていれば、ログインしていなくても見られる。コードは主催者にだけ返す
        mockMvc.perform(get("/api/invites/" + code)).andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("内輪の会"))
                .andExpect(jsonPath("$.inviteOnly").value(true))
                .andExpect(jsonPath("$.inviteCode").isEmpty());
    }

    @Test
    void renewingTheLinkMakesTheOldOneUseless() throws Exception {
        Cookie host = registerAndLogin();
        JsonNode event = create(host, inviteOnly("内輪の会"));
        String oldCode = event.get("inviteCode").asString();
        String newCode = body(perform(post("/api/events/" + event.get("id").asString() + "/invite-code").cookie(host)))
                .get("inviteCode").asString();
        assertNotEquals(oldCode, newCode);
        mockMvc.perform(get("/api/invites/" + oldCode)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/invites/" + newCode)).andExpect(status().isOk());
    }

    @Test
    void aPublicEventHasNoInviteLink() throws Exception {
        Cookie host = registerAndLogin();
        String id = create(host, venue("公開")).get("id").asString();
        mockMvc.perform(post("/api/events/" + id + "/invite-code").cookie(host)).andExpect(status().isConflict());
    }

    @Test
    void theHostCanEdit() throws Exception {
        Cookie host = registerAndLogin();
        String path = "/api/events/" + create(host, venue("前")).get("id").asString();
        Map<String, Object> changed = inviteOnly(" 後 ");
        changed.remove("capacity");
        mockMvc.perform(json(put(path).cookie(host), changed)).andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("後"))
                .andExpect(jsonPath("$.capacity").isEmpty())
                .andExpect(jsonPath("$.inviteCode").isNotEmpty());
    }

    @Test
    void othersCannotChangeAnEvent() throws Exception {
        String path = "/api/events/" + create(registerAndLogin(), venue("公開")).get("id").asString();
        Cookie other = registerAndLogin();
        mockMvc.perform(json(put(path).cookie(other), venue("乗っ取り"))).andExpect(status().isForbidden());
        mockMvc.perform(post(path + "/cancel").cookie(other)).andExpect(status().isForbidden());
        mockMvc.perform(post(path + "/invite-code").cookie(other)).andExpect(status().isForbidden());
        mockMvc.perform(json(put(path), venue("ログインなし"))).andExpect(status().isUnauthorized());
    }

    @Test
    void aCancelledEventStaysVisibleButCannotBeChanged() throws Exception {
        Cookie host = registerAndLogin();
        String path = "/api/events/" + create(host, venue("雨で中止")).get("id").asString();
        mockMvc.perform(post(path + "/cancel").cookie(host)).andExpect(status().isOk())
                .andExpect(jsonPath("$.cancelled").value(true));
        mockMvc.perform(get(path)).andExpect(status().isOk()).andExpect(jsonPath("$.cancelled").value(true));
        mockMvc.perform(json(put(path).cookie(host), venue("やっぱり開く"))).andExpect(status().isConflict());
        mockMvc.perform(post(path + "/cancel").cookie(host)).andExpect(status().isConflict());
    }

    @Test
    void aFinishedEventCannotBeChanged() throws Exception {
        Cookie host = registerAndLogin();
        String id = create(host, venue("終わった会")).get("id").asString();
        finish(id);
        mockMvc.perform(get("/api/events/" + id)).andExpect(status().isOk());
        mockMvc.perform(json(put("/api/events/" + id).cookie(host), venue("編集"))).andExpect(status().isConflict());
        mockMvc.perform(post("/api/events/" + id + "/cancel").cookie(host)).andExpect(status().isConflict());
    }

    @ParameterizedTest
    @CsvSource({
            "title, '  ', タイトルを入力してください",
            "startsAt, 2020-01-01T00:00:00Z, 開始はこれからの日時にしてください",
            "endsAt, 2020-01-01T00:00:00Z, 終了は開始より後にしてください",
            "endsAt, 2099-01-01T00:00:00Z, 日時は3年以内にしてください",
            "prefecture, 江戸, 都道府県を選んでください",
            "place, ' ', 住所か会場名を入力してください",
            "capacity, 0, 定員は1〜1000人で入力してください",
            "capacity, 1001, 定員は1〜1000人で入力してください",
    })
    void wrongInputIsRefused(String field, String value, String message) throws Exception {
        Map<String, Object> params = venue("確認");
        params.put(field, value);
        mockMvc.perform(json(post("/api/events").cookie(registerAndLogin()), params)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.endsWith(message)));
    }

    @ParameterizedTest
    @CsvSource({"javascript:alert(1)", "meet.example.com", "https://", "ftp://example.com/a"})
    void onlyWebUrlsAreAccepted(String url) throws Exception {
        Map<String, Object> params = online("確認");
        params.put("onlineUrl", url);
        mockMvc.perform(json(post("/api/events").cookie(registerAndLogin()), params)).andExpect(status().isBadRequest());
    }

    @Test
    void tooManyPostsAreRefused() throws Exception {
        Cookie host = registerAndLogin();
        for (int i = 0; i < EventController.CREATES; i++) {
            create(host, venue("連続 " + i));
        }
        mockMvc.perform(json(post("/api/events").cookie(host), venue("多すぎ"))).andExpect(status().isTooManyRequests());
    }
}
