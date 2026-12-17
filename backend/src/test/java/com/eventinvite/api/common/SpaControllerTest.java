package com.eventinvite.api.common;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SpaControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void screenUrlsReturnTheReactApp() throws Exception {
        for (String path : new String[]{"/login", "/register", "/verify-email", "/forgot-password",
                "/reset-password", "/settings", "/events/new", "/events/1", "/events/1/edit", "/invite/abc", "/me/events",
                "/me/events/hosting", "/me/events/bookmarks", "/calendar", "/notifications", "/admin/reports"}) {
            mockMvc.perform(get(path)).andExpect(forwardedUrl("/index.html"));
        }
    }

    @Test
    void apiAndUnknownUrlsAreNotForwarded() throws Exception {
        mockMvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/unknown")).andExpect(status().isNotFound());
    }
}
