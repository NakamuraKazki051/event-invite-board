package com.eventinvite.api.user;

import com.eventinvite.api.ApiTestSupport;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** アカウントの削除 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AccountDeletionTest extends ApiTestSupport {

    @Autowired
    private UserIconRepository icons;

    private ResultActions deleteAccount(Cookie token, String password) throws Exception {
        return mockMvc.perform(json(delete("/api/users/me").cookie(token), Map.of("password", password)));
    }

    @Test
    void deletingRemovesTheUserAndIconAndLogsOutEveryDevice() throws Exception {
        String name = newName();
        Cookie pc = registerAndLogin(name);
        Cookie phone = login(name);
        String id = body(perform(get("/api/auth/me").cookie(pc))).get("id").asString();
        UserIcon icon = new UserIcon(id);
        icon.replace("image/png", new byte[]{1}, Instant.now());
        icons.saveAndFlush(icon);

        deleteAccount(pc, PASSWORD).andExpect(status().isNoContent());

        assertFalse(icons.existsById(id));
        // どの端末でも使えず、ログインもできない
        mockMvc.perform(get("/api/auth/me").cookie(pc)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/me").cookie(phone)).andExpect(status().isUnauthorized());
        mockMvc.perform(json(post("/api/auth/login"), Map.of("email", name + "@example.com", "password", PASSWORD)))
                .andExpect(status().isUnauthorized());
        // 同じメールアドレスで登録し直せる
        mockMvc.perform(json(post("/api/auth/register"), registerParams(name))).andExpect(status().isCreated());
    }

    @Test
    void theResponseClearsTheCookie() throws Exception {
        Cookie cleared = deleteAccount(registerAndLogin(), PASSWORD).andExpect(status().isNoContent())
                .andReturn().getResponse().getCookie("EVENT_TOKEN");
        assertEquals(0, cleared.getMaxAge());
    }

    @Test
    void aWrongPasswordDeletesNothing() throws Exception {
        String name = newName();
        Cookie token = registerAndLogin(name);
        deleteAccount(token, "wrong-password").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("パスワードが正しくありません"));
        mockMvc.perform(get("/api/auth/me").cookie(token)).andExpect(status().isOk());
    }

    @Test
    void tooManyWrongPasswordsAreRefused() throws Exception {
        Cookie token = registerAndLogin();
        for (int i = 0; i < AccountController.DELETE_ATTEMPTS; i++) {
            deleteAccount(token, "wrong-password").andExpect(status().isBadRequest());
        }
        deleteAccount(token, PASSWORD).andExpect(status().isTooManyRequests());
    }

    @Test
    void needsALoginAndAPassword() throws Exception {
        mockMvc.perform(json(delete("/api/users/me"), Map.of("password", PASSWORD))).andExpect(status().isUnauthorized());
        mockMvc.perform(json(delete("/api/users/me").cookie(registerAndLogin()), Map.of("password", "")))
                .andExpect(status().isBadRequest());
    }
}
