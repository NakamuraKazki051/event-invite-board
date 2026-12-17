package com.eventinvite.api.event;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 一覧と検索 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class EventListTest extends EventTestSupport {

    private Cookie host;

    @BeforeEach
    void login() throws Exception {
        host = registerAndLogin();
    }

    private JsonNode list(String... params) throws Exception {
        MockHttpServletRequestBuilder request = get("/api/events");
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        var result = perform(request);
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return body(result);
    }

    private static List<String> titles(JsonNode page) {
        List<String> titles = new ArrayList<>();
        page.get("events").forEach(e -> titles.add(e.get("title").asString()));
        return titles;
    }

    private void createAt(String title, long hours) throws Exception {
        Map<String, Object> params = venue(title);
        params.put("startsAt", hoursLater(hours).toString());
        params.put("endsAt", hoursLater(hours + 1).toString());
        create(host, params);
    }

    @Test
    void publicEventsComeInOrderOfStart() throws Exception {
        createAt("あと", 48);
        createAt("さき", 3);
        create(host, inviteOnly("招待制"));
        JsonNode page = list();
        assertEquals(List.of("さき", "あと"), titles(page));
        assertEquals(2, page.get("total").asInt());
        assertTrue(page.get("nextCursor").isNull());
        // 招待制は、主催者の一覧にも出さない。検索にもかからない
        assertEquals(List.of("さき", "あと"), titles(body(perform(get("/api/events").cookie(host)))));
        assertEquals(List.of(), titles(list("q", "招待制")));
    }

    @Test
    void cancelledEventsStayInTheList() throws Exception {
        String id = create(host, venue("中止の会")).get("id").asString();
        perform(post("/api/events/" + id + "/cancel").cookie(host));
        assertTrue(list().get("events").get(0).get("cancelled").asBoolean());
    }

    @Test
    void everyWordMustMatch() throws Exception {
        create(host, venue("React もくもく会"));
        create(host, venue("Java もくもく会"));
        create(host, online("オンライン会"));
        assertEquals(List.of("React もくもく会"), titles(list("q", "もくもく　react")));
        assertEquals(2, list("q", "青葉ビル").get("total").asInt());
        // 参加URLは見てよい人が限られるので、検索では見つからない
        assertEquals(0, list("q", "meet.example.com").get("total").asInt());
    }

    @Test
    void wildcardsAreOrdinaryCharacters() throws Exception {
        create(host, venue("参加費100%引き!"));
        create(host, venue("ふつうの会"));
        assertEquals(List.of("参加費100%引き!"), titles(list("q", "%")));
        assertEquals(List.of("参加費100%引き!"), titles(list("q", "!")));
        assertEquals(List.of(), titles(list("q", "_")));
    }

    @Test
    void filtersNarrowTheList() throws Exception {
        create(host, venue("東京"));
        Map<String, Object> osaka = venue("大阪");
        osaka.put("prefecture", "大阪府");
        osaka.put("category", "MUSIC");
        create(host, osaka);
        create(host, online("オンライン"));
        createAt("来月", 24 * 40);

        assertEquals(List.of("大阪"), titles(list("prefecture", "大阪府")));
        assertEquals(List.of("大阪"), titles(list("category", "MUSIC")));
        assertEquals(List.of("オンライン"), titles(list("online", "true")));
        assertEquals(List.of("東京", "大阪", "オンライン"), titles(list("days", "7")));
        assertEquals(List.of(), titles(list("prefecture", "大阪府", "category", "STUDY")));
    }

    @Test
    void nextPagesMissNothingEvenWhenEventsStartTogether() throws Exception {
        for (int i = 0; i < EventController.CREATES; i++) {
            create(host, venue("同時 " + i));
        }
        host = registerAndLogin();
        for (int i = 0; i < 5; i++) {
            create(host, venue("同時 " + (20 + i)));
        }
        JsonNode first = list();
        assertEquals(EventController.PAGE_SIZE, first.get("events").size());
        assertEquals(25, first.get("total").asInt());
        JsonNode second = list("cursor", first.get("nextCursor").asString());
        assertEquals(List.of("同時 20", "同時 21", "同時 22", "同時 23", "同時 24"), titles(second));
        assertTrue(second.get("nextCursor").isNull());
    }

    @Test
    void wrongConditionsAreRefused() throws Exception {
        for (String query : new String[]{"cursor=abc", "days=-1", "days=9999", "category=NONE", "q=" + "a".repeat(101)}) {
            mockMvc.perform(get("/api/events?" + query)).andExpect(status().isBadRequest());
        }
    }
}
