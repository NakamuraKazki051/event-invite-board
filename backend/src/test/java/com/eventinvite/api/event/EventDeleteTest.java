package com.eventinvite.api.event;

import com.eventinvite.api.image.ImageStorage;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 主催者は、参加する人がいないイベントを削除できる。画像は DB を消し終わってから置き場所から消すので、
 * 本番と同じくコミットさせる(テスト全体をトランザクションで包まない)
 */
@SpringBootTest
@AutoConfigureMockMvc
class EventDeleteTest extends EventTestSupport {

    @Autowired
    private ImageStorage storage;

    @Autowired
    private JdbcTemplate jdbc;

    private final List<String> names = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        // ユーザーを消すと、主催するイベントとその参加・コメントなども消える(ON DELETE CASCADE)
        names.forEach(name -> jdbc.update("delete from users where email = ?", name + "@example.com"));
    }

    private Cookie user() throws Exception {
        String name = newName();
        names.add(name);
        return registerAndLogin(name);
    }

    private int status(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request) throws Exception {
        return perform(request).getResponse().getStatus();
    }

    private String imageKey(String id, Cookie host) throws Exception {
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(20, 20, BufferedImage.TYPE_INT_RGB), "png", png);
        String url = body(mockMvc.perform(multipart(HttpMethod.PUT, "/api/events/" + id + "/image")
                .file(new MockMultipartFile("image", "a.png", "image/png", png.toByteArray())).cookie(host)).andReturn())
                .get("imageUrl").asString();
        return url.substring(url.lastIndexOf('/') + 1);
    }

    @Test
    void theHostDeletesAnEventNobodyJoinedWithItsImageAndComments() throws Exception {
        Cookie host = user();
        String id = create(host, venue("消す会")).get("id").asString();
        String key = imageKey(id, host);
        assertNotNull(storage.get(key));
        Cookie other = user();
        assertEquals(201, status(json(post("/api/events/" + id + "/comments").cookie(other), Map.of("body", "質問です"))));
        assertTrue(status(put("/api/events/" + id + "/bookmark").cookie(other)) < 300);

        assertEquals(204, status(delete("/api/events/" + id).cookie(host)));

        assertEquals(404, status(get("/api/events/" + id).cookie(host)));
        assertNull(storage.get(key));
        assertEquals(0, jdbc.queryForObject("select count(*) from comments where event_id = ?", Integer.class, id));
        assertEquals(0, jdbc.queryForObject("select count(*) from bookmarks where event_id = ?", Integer.class, id));
    }

    @Test
    void anEventWithParticipantsCannotBeDeleted() throws Exception {
        Cookie host = user();
        String id = create(host, venue("参加者のいる会")).get("id").asString();
        assertEquals(200, status(json(post("/api/events/" + id + "/participation").cookie(user()), Map.of())));

        // 知らせずに消えると困るので、中止してもらう(中止しても参加者がいれば消せない)
        assertEquals(409, status(delete("/api/events/" + id).cookie(host)));
        assertEquals(200, status(post("/api/events/" + id + "/cancel").cookie(host)));
        assertEquals(409, status(delete("/api/events/" + id).cookie(host)));
        assertEquals(200, status(get("/api/events/" + id).cookie(host)));
    }

    @Test
    void aCancelledEventNobodyJoinedCanBeDeleted() throws Exception {
        Cookie host = user();
        String id = create(host, venue("中止した会")).get("id").asString();
        assertEquals(200, status(post("/api/events/" + id + "/cancel").cookie(host)));

        assertEquals(204, status(delete("/api/events/" + id).cookie(host)));
    }

    @Test
    void onlyTheHostCanDelete() throws Exception {
        Cookie host = user();
        String id = create(host, venue("ほかの人の会")).get("id").asString();

        assertEquals(403, status(delete("/api/events/" + id).cookie(user())));
        assertEquals(401, status(delete("/api/events/" + id)));
        assertEquals(404, status(delete("/api/events/999999").cookie(host)));
        assertEquals(200, status(get("/api/events/" + id).cookie(host)));
    }
}
