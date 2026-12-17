package com.eventinvite.api.event;

import com.eventinvite.api.ApiTestSupport;
import jakarta.servlet.http.Cookie;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** イベントを API で作るヘルパー */
public abstract class EventTestSupport extends ApiTestSupport {

    protected static Instant hoursLater(long hours) {
        return Instant.now().truncatedTo(ChronoUnit.HOURS).plus(Duration.ofHours(hours + 1));
    }

    /** 会場で開く公開イベント。変えたいところだけ put する */
    protected static Map<String, Object> venue(String title) {
        Map<String, Object> params = new HashMap<>();
        params.put("title", title);
        params.put("description", "説明です");
        params.put("category", "STUDY");
        params.put("startsAt", hoursLater(24).toString());
        params.put("endsAt", hoursLater(26).toString());
        params.put("online", false);
        params.put("prefecture", "東京都");
        params.put("place", "渋谷区 青葉ビル");
        params.put("capacity", 10);
        params.put("inviteOnly", false);
        return params;
    }

    protected static Map<String, Object> inviteOnly(String title) {
        Map<String, Object> params = venue(title);
        params.put("inviteOnly", true);
        return params;
    }

    protected static Map<String, Object> online(String title) {
        Map<String, Object> params = venue(title);
        params.put("online", true);
        params.put("onlineUrl", "https://meet.example.com/abc");
        return params;
    }

    protected JsonNode create(Cookie token, Map<String, Object> params) throws Exception {
        MvcResult result = perform(json(post("/api/events").cookie(token), params));
        assertEquals(201, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return body(result);
    }
}
