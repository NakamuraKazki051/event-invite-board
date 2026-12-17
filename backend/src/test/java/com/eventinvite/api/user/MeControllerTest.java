package com.eventinvite.api.user;

import com.eventinvite.api.ApiTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import jakarta.servlet.http.Cookie;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;

import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MeControllerTest extends ApiTestSupport {

    private static final byte[] PNG = image("png");
    private static final byte[] JPEG = image("jpeg");

    private static byte[] image(String format) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            ImageIO.write(new BufferedImage(4, 3, BufferedImage.TYPE_INT_RGB), format, out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    /** multipart() は POST になるので、PUT に変える */
    private static MockMultipartHttpServletRequestBuilder putIcon(Cookie session, String contentType,
                                                                  byte[] data) {
        MockMultipartHttpServletRequestBuilder request = multipart("/api/me/icon");
        if (data != null) {
            request.file(new MockMultipartFile("icon", "icon", contentType, data));
        }
        request.cookie(session).with(r -> {
            r.setMethod("PUT");
            return r;
        });
        return request;
    }

    @Test
    void displayNameCanBeChangedAndIsStripped() throws Exception {
        Cookie session = registerAndLogin();
        mockMvc.perform(json(patch("/api/me/profile").cookie(session), Map.of("displayName", "  アリス  ")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("アリス"));
        mockMvc.perform(get("/api/auth/me").cookie(session)).andExpect(jsonPath("$.displayName").value("アリス"));
    }

    @Test
    void blankOrTooLongDisplayNamesAreRejected() throws Exception {
        Cookie session = registerAndLogin();
        mockMvc.perform(json(patch("/api/me/profile").cookie(session), Map.of("displayName", "   ")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(patch("/api/me/profile").cookie(session), Map.of("displayName", "あ".repeat(51))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(patch("/api/me/profile").cookie(session), Map.of("displayName", "あ".repeat(50))))
                .andExpect(status().isOk());
    }

    @Test
    void bioCanBeChangedAndClearedWithoutTouchingTheName() throws Exception {
        Cookie session = registerAndLogin();
        String name = body(perform(get("/api/auth/me").cookie(session))).get("displayName").asString();
        mockMvc.perform(json(patch("/api/me/profile").cookie(session), Map.of("bio", " 勉強会を\n開いています ")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bio").value("勉強会を\n開いています"))
                .andExpect(jsonPath("$.displayName").value(name));
        // 絵文字も1字と数える
        mockMvc.perform(json(patch("/api/me/profile").cookie(session), Map.of("bio", "👨‍👩‍👧".repeat(200))))
                .andExpect(status().isOk());
        mockMvc.perform(json(patch("/api/me/profile").cookie(session), Map.of("bio", "あ".repeat(201))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(patch("/api/me/profile").cookie(session), Map.of("bio", "")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bio").isEmpty());
    }

    @Test
    void iconCanBeSetReplacedAndRemoved() throws Exception {
        Cookie session = registerAndLogin();
        String iconPath = "/api/users/" + body(perform(get("/api/auth/me").cookie(session))).get("id").asString() + "/icon";

        MvcResult first = mockMvc.perform(putIcon(session, "image/png", PNG)).andReturn();
        assertEquals(200, first.getResponse().getStatus(), first.getResponse().getContentAsString());
        String firstVersion = body(first).get("iconUpdatedAt").asString();

        // ログインしていない人にも見える(公開イベントの主催者のアイコン)
        mockMvc.perform(get(iconPath))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(header().string("Cache-Control", startsWith("max-age=")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes(PNG));

        Thread.sleep(5);
        MvcResult second = mockMvc.perform(putIcon(session, "image/jpeg", JPEG)).andReturn();
        assertEquals(200, second.getResponse().getStatus());
        assertNotEquals(firstVersion, body(second).get("iconUpdatedAt").asString(), "変更したら URL の ?v= も変わる");
        MvcResult image = perform(get(iconPath));
        assertEquals("image/jpeg", image.getResponse().getContentType());
        assertArrayEquals(JPEG, image.getResponse().getContentAsByteArray());

        mockMvc.perform(delete("/api/me/icon").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.iconUpdatedAt").isEmpty());
        mockMvc.perform(get(iconPath)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/auth/me").cookie(session)).andExpect(jsonPath("$.iconUpdatedAt").isEmpty());
    }

    @Test
    void nonImageFilesAreRejectedEvenWithAnImageContentType() throws Exception {
        Cookie session = registerAndLogin();
        byte[] html = "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8);
        mockMvc.perform(putIcon(session, "image/png", html)).andExpect(status().isBadRequest());
        mockMvc.perform(putIcon(session, "image/gif", "GIF89a....".getBytes(StandardCharsets.UTF_8)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(putIcon(session, "image/png", new byte[0])).andExpect(status().isBadRequest());
    }

    @Test
    void wrongRequestFormatsAreNotServerErrors() throws Exception {
        Cookie session = registerAndLogin();
        mockMvc.perform(put("/api/me/icon").cookie(session).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnsupportedMediaType());
        // multipart と名乗っているのに中身が読めない
        mockMvc.perform(put("/api/me/icon").cookie(session).contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isBadRequest());
    }

    @Test
    void brokenImagesAreRejected() throws Exception {
        // 先頭だけ PNG に見せかけたファイル。保存すると、みんなの画面でアイコンが壊れて見える
        byte[] fakePng = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 1, 2, 3};
        mockMvc.perform(putIcon(registerAndLogin(), "image/png", fakePng)).andExpect(status().isBadRequest());
    }

    @Test
    void iconsOverOneMegabyteAreRejected() throws Exception {
        Cookie session = registerAndLogin();
        byte[] tooBig = Arrays.copyOf(PNG, UserIcon.MAX_BYTES + 1);
        mockMvc.perform(putIcon(session, "image/png", tooBig)).andExpect(status().isContentTooLarge());

        byte[] justFits = Arrays.copyOf(PNG, UserIcon.MAX_BYTES);
        mockMvc.perform(putIcon(session, "image/png", justFits)).andExpect(status().isOk());
    }

    @Test
    void missingIconPartIsABadRequest() throws Exception {
        Cookie session = registerAndLogin();
        mockMvc.perform(putIcon(session, null, null)).andExpect(status().isBadRequest());
    }

    @Test
    void settingsRequireLogin() throws Exception {
        mockMvc.perform(json(patch("/api/me/profile"), Map.of("displayName", "x"))).andExpect(status().isUnauthorized());
        mockMvc.perform(putIcon(new Cookie("EVENT_TOKEN", "not-a-jwt"), "image/png", PNG)).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/me/icon")).andExpect(status().isUnauthorized());
    }
}
