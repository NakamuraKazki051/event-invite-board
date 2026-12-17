package com.eventinvite.api.comment;

import com.eventinvite.api.event.EventTestSupport;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** コメントと、ブロック・ミュート */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CommentTest extends EventTestSupport {

    private Cookie host;
    private Cookie guest;
    private String hostId;
    private String guestId;

    @BeforeEach
    void users() throws Exception {
        host = registerAndLogin();
        guest = registerAndLogin();
        hostId = userId(host);
        guestId = userId(guest);
    }

    private String userId(Cookie token) throws Exception {
        return body(perform(get("/api/auth/me").cookie(token))).get("id").asString();
    }

    private String publicEvent() throws Exception {
        return create(host, venue("会")).get("id").asString();
    }

    private ResultActions comment(String eventId, Cookie token, String text) throws Exception {
        return mockMvc.perform(json(post("/api/events/" + eventId + "/comments").cookie(token), Map.of("body", text)));
    }

    private ResultActions join(String eventId, Cookie token) throws Exception {
        return mockMvc.perform(json(post("/api/events/" + eventId + "/participation").cookie(token), Map.of()));
    }

    private List<String> comments(String eventId, Cookie token) throws Exception {
        MockHttpServletRequestBuilder request = get("/api/events/" + eventId + "/comments");
        List<String> texts = new ArrayList<>();
        body(perform(token == null ? request : request.cookie(token))).get("comments")
                .forEach(c -> texts.add(c.get("body").asString()));
        return texts;
    }

    private void restrict(String kind, Cookie owner, String targetId) throws Exception {
        mockMvc.perform(put("/api/me/restrictions/" + kind + "/" + targetId).cookie(owner)).andExpect(status().isNoContent());
    }

    @Test
    void anyoneCanReadAndOnlyTheWriterCanDelete() throws Exception {
        String event = publicEvent();
        String id = body(comment(event, guest, " 途中からでも大丈夫ですか？ ").andExpect(status().isCreated())
                .andExpect(jsonPath("$.mine").value(true)).andExpect(jsonPath("$.byHost").value(false)).andReturn())
                .get("id").asString();
        comment(event, host, "大丈夫です").andExpect(jsonPath("$.byHost").value(true));
        assertEquals(List.of("大丈夫です", "途中からでも大丈夫ですか？"), comments(event, null));
        mockMvc.perform(get("/api/events/" + event + "/comments"))
                .andExpect(jsonPath("$.comments[1].mine").value(false))
                .andExpect(jsonPath("$.comments[1].user.email").doesNotExist());

        mockMvc.perform(delete("/api/comments/" + id).cookie(host)).andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/comments/" + id).cookie(guest)).andExpect(status().isNoContent());
        assertEquals(List.of("大丈夫です"), comments(event, null));
    }

    @Test
    void emptyTooLongAndTooManyCommentsAreRefused() throws Exception {
        String event = publicEvent();
        comment(event, guest, "  ").andExpect(status().isBadRequest());
        comment(event, guest, "あ".repeat(501)).andExpect(status().isBadRequest());
        for (int i = 0; i < CommentController.POSTS; i++) {
            comment(event, guest, "あ".repeat(500)).andExpect(status().isCreated());
        }
        comment(event, guest, "多すぎ").andExpect(status().isTooManyRequests());
    }

    @Test
    void olderCommentsAreOnTheNextPage() throws Exception {
        String event = publicEvent();
        for (int i = 0; i < CommentController.PAGE_SIZE + 1; i++) {
            comment(event, i % 2 == 0 ? host : guest, "コメント " + i).andExpect(status().isCreated());
        }
        JsonNode first = body(perform(get("/api/events/" + event + "/comments")));
        assertEquals(CommentController.PAGE_SIZE, first.get("comments").size());
        JsonNode second = body(perform(get("/api/events/" + event + "/comments")
                .param("cursor", first.get("nextCursor").asString())));
        assertEquals("コメント 0", second.get("comments").get(0).get("body").asString());
        assertTrue(second.get("nextCursor").isNull());
    }

    @Test
    void inviteOnlyCommentsNeedTheCode() throws Exception {
        JsonNode event = create(host, inviteOnly("内輪の会"));
        String path = "/api/events/" + event.get("id").asString() + "/comments";
        String code = event.get("inviteCode").asString();
        mockMvc.perform(get(path)).andExpect(status().isNotFound());
        mockMvc.perform(get(path).cookie(guest).param("inviteCode", "wrong")).andExpect(status().isNotFound());
        mockMvc.perform(get(path).param("inviteCode", code)).andExpect(status().isOk());
        mockMvc.perform(json(post(path).cookie(guest), Map.of("body", "こんにちは"))).andExpect(status().isNotFound());
        mockMvc.perform(json(post(path).cookie(guest), Map.of("body", "こんにちは", "inviteCode", code)))
                .andExpect(status().isCreated());
    }

    @Test
    void aBlockedPersonCannotJoinOrComment() throws Exception {
        String event = publicEvent();
        join(event, guest).andExpect(status().isOk());
        comment(event, guest, "前のコメント");

        restrict("BLOCK", host, guestId);
        restrict("BLOCK", host, guestId);

        // 参加者から外れ、もう参加もコメントもできない
        mockMvc.perform(get("/api/events/" + event).cookie(guest)).andExpect(jsonPath("$.joined").value(false))
                .andExpect(jsonPath("$.participantCount").value(0));
        join(event, guest).andExpect(status().isForbidden());
        comment(event, guest, "もう一度").andExpect(status().isForbidden());
        // 前のコメントは、ブロックした人にだけ見えなくなる
        assertEquals(List.of(), comments(event, host));
        assertEquals(List.of("前のコメント"), comments(event, null));

        mockMvc.perform(get("/api/me/restrictions").cookie(host)).andExpect(jsonPath("$.blocked.length()").value(1))
                .andExpect(jsonPath("$.blocked[0].id").value(guestId)).andExpect(jsonPath("$.muted").isEmpty());
        mockMvc.perform(delete("/api/me/restrictions/BLOCK/" + guestId).cookie(host)).andExpect(status().isNoContent());
        join(event, guest).andExpect(status().isOk());
    }

    @Test
    void mutingHidesEventsAndCommentsOnlyFromMe() throws Exception {
        String event = publicEvent();
        comment(event, host, "主催者のコメント");
        restrict("MUTE", guest, hostId);

        mockMvc.perform(get("/api/events").cookie(guest)).andExpect(jsonPath("$.events").isEmpty())
                .andExpect(jsonPath("$.total").value(0));
        mockMvc.perform(get("/api/events")).andExpect(jsonPath("$.total").value(1));
        assertEquals(List.of(), comments(event, guest));
        assertEquals(List.of("主催者のコメント"), comments(event, host));
        // ミュートは見えなくするだけ。参加もコメントもできる
        join(event, guest).andExpect(status().isOk());

        mockMvc.perform(delete("/api/me/restrictions/MUTE/" + hostId).cookie(guest)).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/events").cookie(guest)).andExpect(jsonPath("$.total").value(1));
    }

    @Test
    void wrongTargetsAreRefused() throws Exception {
        mockMvc.perform(put("/api/me/restrictions/BLOCK/" + hostId).cookie(host)).andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/me/restrictions/BLOCK/nobody").cookie(host)).andExpect(status().isNotFound());
        mockMvc.perform(put("/api/me/restrictions/OTHER/" + guestId).cookie(host)).andExpect(status().isBadRequest());
    }
}
