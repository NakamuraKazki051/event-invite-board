package com.eventinvite.api.notification;

import com.eventinvite.api.event.EventTestSupport;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import java.sql.Timestamp;
import java.time.Duration;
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

/** 通知 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class NotificationTest extends EventTestSupport {

    @Autowired
    private Notifier notifier;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager em;

    private Cookie host;
    private Cookie guest;
    private String guestName;
    private Map<String, Object> params;
    private String event;

    @BeforeEach
    void joinedEvent() throws Exception {
        host = registerAndLogin();
        guestName = newName();
        guest = registerAndLogin(guestName);
        params = venue("会");
        event = create(host, params).get("id").asString();
        join();
    }

    private void join() throws Exception {
        mockMvc.perform(json(post("/api/events/" + event + "/participation").cookie(guest), Map.of())).andExpect(status().isOk());
    }

    private void comment(Cookie token) throws Exception {
        mockMvc.perform(json(post("/api/events/" + event + "/comments").cookie(token), Map.of("body", "質問")))
                .andExpect(status().isCreated());
    }

    private List<String> kinds(Cookie token) throws Exception {
        List<String> kinds = new ArrayList<>();
        page(token).get("notifications").forEach(n -> kinds.add(n.get("kind").asString()));
        return kinds;
    }

    private JsonNode page(Cookie token) throws Exception {
        return body(perform(get("/api/me/notifications").cookie(token)));
    }

    private int unread(Cookie token) throws Exception {
        return body(perform(get("/api/me/notifications/unread-count").cookie(token))).get("count").asInt();
    }

    @Test
    void theHostHearsAboutJoinsAndComments() throws Exception {
        comment(guest);
        comment(host);
        assertEquals(List.of("COMMENTED", "JOINED"), kinds(host));
        mockMvc.perform(get("/api/me/notifications").cookie(host))
                .andExpect(jsonPath("$.notifications[0].actorName").value("表示名 " + guestName))
                .andExpect(jsonPath("$.notifications[0].eventTitle").value("会"));
        assertEquals(List.of(), kinds(guest));
    }

    @Test
    void joiningAgainAndAgainDoesNotRepeatTheNotification() throws Exception {
        perform(delete("/api/events/" + event + "/participation").cookie(guest));
        join();
        assertEquals(List.of("JOINED"), kinds(host));
    }

    @Test
    void participantsHearAboutNewTimesAndCancellation() throws Exception {
        params.put("description", "説明だけ直した");
        perform(json(put("/api/events/" + event).cookie(host), params));
        assertEquals(List.of(), kinds(guest));

        params.put("endsAt", hoursLater(30).toString());
        mockMvc.perform(json(put("/api/events/" + event).cookie(host), params)).andExpect(status().isOk());
        params.put("place", "新しい会場");
        mockMvc.perform(json(put("/api/events/" + event).cookie(host), params)).andExpect(status().isOk());
        perform(post("/api/events/" + event + "/cancel").cookie(host));
        assertEquals(List.of("EVENT_CANCELLED", "EVENT_CHANGED", "EVENT_CHANGED"), kinds(guest));
        // 参加していない人には届かない
        assertEquals(List.of(), kinds(registerAndLogin()));
    }

    @Test
    void mutedPeopleAreSilent() throws Exception {
        String guestId = body(perform(get("/api/auth/me").cookie(guest))).get("id").asString();
        perform(put("/api/me/restrictions/MUTE/" + guestId).cookie(host));
        comment(guest);
        assertEquals(List.of("JOINED"), kinds(host));
    }

    @Test
    void onlyWhatWasShownBecomesRead() throws Exception {
        assertEquals(1, unread(host));
        long shown = page(host).get("notifications").get(0).get("id").asLong();
        comment(guest);
        assertEquals(2, unread(host));
        mockMvc.perform(json(post("/api/me/notifications/read").cookie(host), Map.of("upTo", shown)))
                .andExpect(status().isNoContent());
        assertEquals(1, unread(host));
    }

    @Test
    void oldNotificationsAreDeleted() throws Exception {
        comment(guest);
        em.flush();
        jdbc.update("UPDATE notifications SET created_at = ? WHERE kind = 'JOINED'",
                Timestamp.from(Instant.now().minus(Notifier.KEEP).minus(Duration.ofHours(1))));
        notifier.deleteOld();
        assertEquals(List.of("COMMENTED"), kinds(host));
    }
}
