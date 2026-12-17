package com.eventinvite.api;

import com.eventinvite.api.auth.CurrentUser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import jakarta.servlet.http.Cookie;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** API 経由でユーザーを作るヘルパー。別ユーザーとして操作したいときは、その人のログインの Cookie(JWT)を渡す */
public abstract class ApiTestSupport {

    protected static final String PASSWORD = "correcthorsebattery";

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    /** 重ならない名前。登録するとメールアドレスは「名前@example.com」になる */
    protected static String newName() {
        return "u" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    protected static Map<String, Object> registerParams(String name) {
        Map<String, Object> params = new HashMap<>();
        params.put("email", name + "@example.com");
        params.put("password", PASSWORD);
        params.put("displayName", "表示名 " + name);
        return params;
    }

    protected MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Object body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
    }

    protected MvcResult perform(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request).andReturn();
    }

    protected JsonNode body(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    protected Cookie login(String name) throws Exception {
        MvcResult result = perform(json(post("/api/auth/login"),
                Map.of("email", name + "@example.com", "password", PASSWORD)));
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        Cookie token = result.getResponse().getCookie(CurrentUser.COOKIE_NAME);
        assertNotNull(token, "ログインの応答に Cookie が無い");
        return token;
    }

    protected Cookie registerAndLogin(String name) throws Exception {
        MvcResult result = perform(json(post("/api/auth/register"), registerParams(name)));
        assertEquals(201, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return login(name);
    }

    protected Cookie registerAndLogin() throws Exception {
        return registerAndLogin(newName());
    }

}
