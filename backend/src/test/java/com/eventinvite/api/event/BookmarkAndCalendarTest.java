package com.eventinvite.api.event;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 気になる、カレンダーの月表示、.ics */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BookmarkAndCalendarTest extends EventTestSupport {

    private Cookie host;
    private Cookie guest;

    @BeforeEach
    void users() throws Exception {
        host = registerAndLogin();
        guest = registerAndLogin();
    }

    private List<String> titles(JsonNode events) {
        List<String> titles = new ArrayList<>();
        events.forEach(e -> titles.add(e.get("title").asString()));
        return titles;
    }

    private List<String> bookmarks() throws Exception {
        return titles(body(perform(get("/api/me/events?kind=BOOKMARKED").cookie(guest))).get("events"));
    }

    private void createAt(String title, boolean inviteOnly, Instant start) throws Exception {
        Map<String, Object> params = venue(title);
        params.put("inviteOnly", inviteOnly);
        params.put("startsAt", start.toString());
        params.put("endsAt", start.plusSeconds(3600).toString());
        create(host, params);
    }

    private String ics(MockHttpServletRequestBuilder request) throws Exception {
        var response = perform(request).getResponse();
        assertEquals(200, response.getStatus());
        assertTrue(response.getContentType().startsWith("text/calendar"));
        return new String(response.getContentAsByteArray(), StandardCharsets.UTF_8);
    }

    @Test
    void bookmarksAreKeptUntilRemoved() throws Exception {
        String path = "/api/events/" + create(host, venue("迷っている会")).get("id").asString();
        mockMvc.perform(put(path + "/bookmark").cookie(guest)).andExpect(status().isNoContent());
        mockMvc.perform(put(path + "/bookmark").cookie(guest)).andExpect(status().isNoContent());
        mockMvc.perform(get(path).cookie(guest)).andExpect(jsonPath("$.bookmarked").value(true));
        mockMvc.perform(get(path).cookie(host)).andExpect(jsonPath("$.bookmarked").value(false));
        assertEquals(List.of("迷っている会"), bookmarks());
        mockMvc.perform(delete(path + "/bookmark").cookie(guest)).andExpect(status().isNoContent());
        assertEquals(List.of(), bookmarks());
    }

    @Test
    void inviteOnlyEventsCannotBeBookmarked() throws Exception {
        String path = "/api/events/" + create(host, inviteOnly("内輪の会")).get("id").asString();
        mockMvc.perform(put(path + "/bookmark").cookie(guest)).andExpect(status().isNotFound());
        mockMvc.perform(put(path + "/bookmark").cookie(host)).andExpect(status().isConflict());

        // 気になるに入れたあとで招待制に変わったら、一覧から消える
        String open = "/api/events/" + create(host, venue("公開の会")).get("id").asString();
        perform(put(open + "/bookmark").cookie(guest));
        perform(json(put(open).cookie(host), inviteOnly("公開の会")));
        assertEquals(List.of(), bookmarks());
    }

    @Test
    void theMonthFollowsJapaneseTime() throws Exception {
        ZonedDateTime first = ZonedDateTime.now(ZoneId.of("Asia/Tokyo")).plusMonths(2).withDayOfMonth(1)
                .withHour(0).withMinute(0).withSecond(0).withNano(0);
        createAt("月の初め", false, first.toInstant());
        createAt("前の月の終わり", false, first.minusMinutes(1).toInstant());
        createAt("招待制", true, first.plusDays(1).toInstant());
        String month = "/api/calendar?month=" + first.toString().substring(0, 7);

        assertEquals(List.of("月の初め"), titles(body(perform(get(month)))));
        assertEquals(List.of("月の初め", "招待制"), titles(body(perform(get(month).cookie(host)))));
        assertEquals(List.of(), titles(body(perform(get(month + "&mine=true").cookie(guest)))));
        assertEquals(List.of("月の初め", "招待制"), titles(body(perform(get(month + "&mine=true").cookie(host)))));
        mockMvc.perform(get("/api/calendar?month=2026-13")).andExpect(status().isBadRequest());
    }

    @Test
    void theIcsFileIsValidAndHidesTheOnlineUrl() throws Exception {
        Map<String, Object> params = online("長いタイトル, 記号; と\\" + "あ".repeat(60));
        params.put("description", "1行目\n2行目");
        String id = create(host, params).get("id").asString();
        String file = ics(get("/api/events/" + id + "/calendar.ics"));
        for (String line : file.split("\r\n")) {
            assertTrue(line.getBytes(StandardCharsets.UTF_8).length <= 75, line);
        }
        // 折り返しを戻すと、元の文になる
        String unfolded = file.replace("\r\n ", "");
        assertTrue(unfolded.contains("SUMMARY:長いタイトル\\, 記号\\; と\\\\" + "あ".repeat(60) + "\r\n"), unfolded);
        assertTrue(unfolded.contains("DESCRIPTION:1行目\\n2行目\\n\\nhttp://localhost:5173/events/" + id), unfolded);
        assertFalse(unfolded.contains("meet.example.com"));

        perform(json(post("/api/events/" + id + "/participation").cookie(guest), Map.of()));
        assertTrue(ics(get("/api/events/" + id + "/calendar.ics").cookie(guest)).contains("meet.example.com"));
    }

    @Test
    void theIcsOfAnInviteOnlyEventNeedsTheCode() throws Exception {
        JsonNode event = create(host, inviteOnly("内輪の会"));
        String path = "/api/events/" + event.get("id").asString() + "/calendar.ics";
        String code = event.get("inviteCode").asString();
        mockMvc.perform(get(path)).andExpect(status().isNotFound());
        assertTrue(ics(get(path).param("inviteCode", code)).replace("\r\n ", "").contains("/invite/" + code));
        perform(post("/api/events/" + event.get("id").asString() + "/cancel").cookie(host));
        assertTrue(ics(get(path).cookie(host)).contains("STATUS:CANCELLED"));
    }
}
