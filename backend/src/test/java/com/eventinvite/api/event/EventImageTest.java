package com.eventinvite.api.event;

import com.eventinvite.api.image.ImageStorage;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** イベントの画像 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class EventImageTest extends EventTestSupport {

    @Autowired
    private ImageStorage storage;
    @Autowired
    private jakarta.persistence.EntityManager em;

    private static byte[] png(int width, int height) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    private ResultActions upload(String id, Cookie token, byte[] data) throws Exception {
        return mockMvc.perform(multipart(HttpMethod.PUT, "/api/events/" + id + "/image")
                .file(new MockMultipartFile("image", "a.png", "image/png", data)).cookie(token));
    }

    private String uploadedUrl(String id, Cookie token, byte[] data) throws Exception {
        return body(upload(id, token, data).andExpect(status().isOk()).andReturn()).get("imageUrl").asString();
    }

    private static String key(String url) {
        return url.substring(url.lastIndexOf('/') + 1);
    }

    @Test
    void theHostCanSetReplaceAndRemoveTheImage() throws Exception {
        Cookie host = registerAndLogin();
        String id = create(host, venue("画像の会")).get("id").asString();
        byte[] first = png(40, 20);
        String firstUrl = uploadedUrl(id, host, first);
        byte[] served = mockMvc.perform(get(firstUrl)).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andReturn().getResponse().getContentAsByteArray();
        assertArrayEquals(first, served);

        // 変えると URL も変わり、前の画像は置き場所から消える
        String secondUrl = uploadedUrl(id, host, png(30, 30));
        mockMvc.perform(get(firstUrl)).andExpect(status().isNotFound());
        assertNull(storage.get(key(firstUrl)));

        mockMvc.perform(delete("/api/events/" + id + "/image").cookie(host)).andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl").isEmpty());
        mockMvc.perform(get(secondUrl)).andExpect(status().isNotFound());
        assertNull(storage.get(key(secondUrl)));
    }

    @Test
    void othersCannotChangeTheImage() throws Exception {
        String id = create(registerAndLogin(), venue("画像の会")).get("id").asString();
        Cookie other = registerAndLogin();
        upload(id, other, png(10, 10)).andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/events/" + id + "/image").cookie(other)).andExpect(status().isForbidden());
    }

    @Test
    void onlyJpegAndPngAreAccepted() throws Exception {
        Cookie host = registerAndLogin();
        String id = create(host, venue("画像の会")).get("id").asString();
        upload(id, host, "<svg/>".getBytes()).andExpect(status().isBadRequest());
        upload(id, host, new byte[0]).andExpect(status().isBadRequest());
        upload(id, host, png(8193, 1)).andExpect(status().isBadRequest());
        // 大きすぎるファイル
        assertEquals(413, upload(id, host, new byte[5 * 1024 * 1024 + 1]).andReturn().getResponse().getStatus());
    }

    @Test
    void deletingTheAccountRemovesEventsAndImages() throws Exception {
        Cookie host = registerAndLogin();
        String id = create(host, venue("消える会")).get("id").asString();
        String url = uploadedUrl(id, host, png(10, 10));
        assertNotNull(storage.get(key(url)));
        // 本番ではリクエストごとに別のトランザクションになる。それに合わせて、読み込んだイベントを手放す
        em.flush();
        em.clear();

        mockMvc.perform(json(delete("/api/users/me").cookie(host), Map.of("password", PASSWORD)))
                .andExpect(status().isNoContent());
        assertNull(storage.get(key(url)));
        mockMvc.perform(get("/api/events/" + id)).andExpect(status().isNotFound());
    }
}
