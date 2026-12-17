package com.eventinvite.api.event;

import com.eventinvite.api.auth.VerificationMailer;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 前日のお知らせメール */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ReminderMailsTest extends EventTestSupport {

    @MockitoBean
    private VerificationMailer mailer;
    @Autowired
    private ReminderMails reminders;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager em;

    private Cookie host;
    private Cookie guest;
    private String address;
    private Map<String, Object> params;
    private String id;

    @BeforeEach
    void joinedEvent() throws Exception {
        host = registerAndLogin();
        String name = newName();
        address = name + "@example.com";
        guest = registerAndLogin(name);
        params = online("会");
        startIn(Duration.ofHours(48));
        id = create(host, params).get("id").asString();
        join();
    }

    private void startIn(Duration duration) {
        Instant start = Instant.now().plus(duration);
        params.put("startsAt", start.toString());
        params.put("endsAt", start.plusSeconds(3600).toString());
    }

    private void join() throws Exception {
        mockMvc.perform(json(post("/api/events/" + id + "/participation").cookie(guest), Map.of())).andExpect(status().isOk());
    }

    /** 時間がたって、開始まで23時間になった */
    private void timePasses() {
        em.flush();
        jdbc.update("UPDATE events SET starts_at = ? WHERE id = ?",
                Timestamp.from(Instant.now().plus(Duration.ofHours(23))), id);
        em.clear();
    }

    private void expectMails(int count) {
        em.clear();
        reminders.sendDue();
        verify(mailer, times(count)).sendReminder(eq(address), any(), any());
    }

    @Test
    void oneMailIsSentTheDayBefore() {
        expectMails(0);
        timePasses();
        expectMails(1);
        expectMails(1);
        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(mailer).sendReminder(eq(address), eq("会"), text.capture());
        assertTrue(text.getValue().contains("https://meet.example.com/abc"));
        assertTrue(text.getValue().contains("http://localhost:5173/events/" + id));
    }

    @Test
    void thoseWhoJoinTheDayBeforeDoNotNeedOne() throws Exception {
        startIn(Duration.ofHours(20));
        id = create(host, params).get("id").asString();
        join();
        em.flush();
        expectMails(0);
    }

    @Test
    void aPostponedEventIsRemindedAgain() throws Exception {
        timePasses();
        expectMails(1);
        startIn(Duration.ofHours(72));
        mockMvc.perform(json(put("/api/events/" + id).cookie(host), params)).andExpect(status().isOk());
        timePasses();
        expectMails(2);
    }

    @Test
    void cancelledEventsAndPeopleWhoOptedOutGetNone() throws Exception {
        mockMvc.perform(json(patch("/api/me/profile").cookie(guest), Map.of("reminderMail", false)))
                .andExpect(jsonPath("$.reminderMail").value(false));
        timePasses();
        expectMails(0);

        guest = registerAndLogin();
        join();
        perform(post("/api/events/" + id + "/cancel").cookie(host));
        em.flush();
        jdbc.update("UPDATE participations SET reminded_at = NULL");
        em.clear();
        reminders.sendDue();
        verify(mailer, never()).sendReminder(any(), any(), any());
    }
}
