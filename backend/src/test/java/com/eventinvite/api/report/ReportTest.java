package com.eventinvite.api.report;

import com.eventinvite.api.event.EventTestSupport;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 通報と、管理者による非表示 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ReportTest extends EventTestSupport {

    private Cookie admin;
    private Cookie host;
    private Cookie guest;
    private String id;

    @BeforeEach
    void event() throws Exception {
        // テストの設定で、admin@example.com だけが管理者
        admin = registerAndLogin("admin");
        host = registerAndLogin();
        guest = registerAndLogin();
        id = create(host, venue("あやしい会")).get("id").asString();
    }

    private ResultActions report(Cookie token, String commentId) throws Exception {
        Map<String, Object> request = new HashMap<>(Map.of("eventId", id, "reason", "SPAM", "detail", "宣伝です"));
        if (commentId != null) {
            request.put("commentId", commentId);
        }
        return mockMvc.perform(json(post("/api/reports").cookie(token), request));
    }

    private String comment(Cookie token) throws Exception {
        return body(perform(json(post("/api/events/" + id + "/comments").cookie(token), Map.of("body", "ひどい言葉"))))
                .get("id").asString();
    }

    private JsonNode reports(boolean handled) throws Exception {
        return body(perform(get("/api/admin/reports?handled=" + handled).cookie(admin))).get("reports");
    }

    private void expectEvent(Cookie token, int status) throws Exception {
        mockMvc.perform(get("/api/events/" + id).cookie(token)).andExpect(status().is(status));
    }

    @Test
    void theSameReportIsKeptOnce() throws Exception {
        String comment = comment(guest);
        report(guest, null).andExpect(status().isNoContent());
        report(guest, null).andExpect(status().isNoContent());
        report(host, comment).andExpect(status().isNoContent());
        JsonNode reports = reports(false);
        assertEquals(2, reports.size());
        assertEquals("ひどい言葉", reports.get(0).get("body").asString());
        assertEquals("宣伝です", reports.get(1).get("detail").asString());
        assertTrue(reports.get(1).get("commentId").isNull());

        report(host, null).andExpect(status().isBadRequest());
        report(guest, comment).andExpect(status().isBadRequest());
        report(host, "999999").andExpect(status().isNotFound());
    }

    @Test
    void aReportedEventCannotBeDeletedUntilAdminsHandleIt() throws Exception {
        // 消せると、管理者が確かめる前に通報の記録ごと消えてしまう
        report(guest, null).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/events/" + id).cookie(host)).andExpect(status().isConflict());
        expectEvent(host, 200);

        String reportId = reports(false).get(0).get("id").asString();
        mockMvc.perform(post("/api/admin/reports/" + reportId + "/handled").cookie(admin)).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/events/" + id).cookie(host)).andExpect(status().isNoContent());
    }

    @Test
    void aReportedCommentAlsoKeepsTheEvent() throws Exception {
        report(host, comment(guest)).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/events/" + id).cookie(host)).andExpect(status().isConflict());
    }

    @Test
    void onlyAdminsCanReview() throws Exception {
        report(guest, null);
        mockMvc.perform(get("/api/me/notifications/unread-count").cookie(admin)).andExpect(jsonPath("$.openReports").value(1));
        mockMvc.perform(get("/api/me/notifications/unread-count").cookie(host)).andExpect(jsonPath("$.openReports").isEmpty());
        mockMvc.perform(get("/api/admin/reports").cookie(host)).andExpect(status().isNotFound());
        mockMvc.perform(put("/api/admin/events/" + id + "/hidden").cookie(host)).andExpect(status().isNotFound());
        expectEvent(guest, 200);
    }

    @Test
    void aHiddenEventIsSeenOnlyByItsHostAndAdmins() throws Exception {
        perform(json(post("/api/events/" + id + "/participation").cookie(guest), Map.of()));
        report(guest, null);
        mockMvc.perform(put("/api/admin/events/" + id + "/hidden").cookie(admin)).andExpect(status().isNoContent());
        expectEvent(guest, 404);
        expectEvent(admin, 200);
        mockMvc.perform(get("/api/events/" + id).cookie(host)).andExpect(jsonPath("$.hidden").value(true));
        mockMvc.perform(get("/api/events?q=あやしい会")).andExpect(jsonPath("$.total").value(0));
        mockMvc.perform(get("/api/me/events?kind=JOINED").cookie(guest)).andExpect(jsonPath("$.total").value(0));
        mockMvc.perform(json(put("/api/events/" + id).cookie(host), venue("直した"))).andExpect(status().isConflict());
        mockMvc.perform(get("/api/me/notifications").cookie(host))
                .andExpect(jsonPath("$.notifications[0].kind").value("EVENT_HIDDEN"));
        assertEquals(0, reports(false).size());
        assertTrue(reports(true).get(0).get("hidden").asBoolean());

        perform(delete("/api/admin/events/" + id + "/hidden").cookie(admin));
        expectEvent(guest, 200);
    }

    @Test
    void aHiddenCommentDisappears() throws Exception {
        String comment = comment(guest);
        report(host, comment);
        String list = "/api/events/" + id + "/comments";
        mockMvc.perform(put("/api/admin/comments/" + comment + "/hidden").cookie(admin)).andExpect(status().isNoContent());
        mockMvc.perform(get(list).cookie(guest)).andExpect(jsonPath("$.comments").isEmpty());
        assertEquals(0, reports(false).size());
        perform(delete("/api/admin/comments/" + comment + "/hidden").cookie(admin));
        mockMvc.perform(get(list).cookie(guest)).andExpect(jsonPath("$.comments.length()").value(1));
    }

    @Test
    void adminsSeeInviteOnlyEventsOnlyWhenReported() throws Exception {
        JsonNode event = create(host, inviteOnly("内輪の会"));
        id = event.get("id").asString();
        expectEvent(admin, 404);
        mockMvc.perform(json(post("/api/reports").cookie(guest),
                Map.of("eventId", id, "reason", "OTHER", "inviteCode", event.get("inviteCode").asString())))
                .andExpect(status().isNoContent());
        expectEvent(admin, 200);
        String reportId = reports(false).get(0).get("id").asString();
        mockMvc.perform(post("/api/admin/reports/" + reportId + "/handled").cookie(admin)).andExpect(status().isNoContent());
        assertEquals(0, reports(false).size());
    }
}
