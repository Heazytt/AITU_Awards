package com.github.yakupovdev.aituawards.integration;

import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

final class AuthHttpTestClient {

    static final String ADMIN_EMAIL = "admin@dev.local";
    static final String ADMIN_PASSWORD = "Dev-Admin-6mQ9sT2x!";
    static final String EXPERT_EMAIL = "expert@dev.local";
    static final String EXPERT_PASSWORD = "Dev-Expert-3hV8nK5w!";
    static final String PARTICIPANT_EMAIL = "participant@dev.local";
    static final String PARTICIPANT_PASSWORD = "Dev-Participant-7rC4bP1y!";

    private final MockMvc mvc;
    private final ObjectMapper json;

    AuthHttpTestClient(MockMvc mvc, ObjectMapper json) {
        this.mvc = mvc;
        this.json = json;
    }

    MockHttpSession login(String email, String password) throws Exception {
        var result = login(csrf(null), email, password, "192.0.2.10")
                .andExpect(status().isOk()).andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    ResultActions login(Csrf csrf, String email, String password, String source) throws Exception {
        return mvc.perform(write(csrf, "/auth/login", Map.of("email", email, "password", password))
                .with(request -> {
                    request.setRemoteAddr(source);
                    return request;
                }));
    }

    ResultActions postJson(MockHttpSession session, String path, Object body) throws Exception {
        return mvc.perform(write(csrf(session), path, body));
    }

    MockHttpServletRequestBuilder write(Csrf csrf, String path, Object body) {
        var request = post("/api" + path).contextPath("/api").session(csrf.session())
                .header(csrf.header(), csrf.token());
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return request;
    }

    Csrf csrf(MockHttpSession session) throws Exception {
        var request = get("/api/auth/csrf").contextPath("/api");
        if (session != null) {
            request.session(session);
        }
        var result = mvc.perform(request).andExpect(status().isOk()).andReturn();
        var body = body(result);
        return new Csrf((MockHttpSession) result.getRequest().getSession(false),
                body.path("headerName").asText(), body.path("token").asText());
    }

    ResultActions getJson(MockHttpSession session, String path) throws Exception {
        return mvc.perform(get("/api" + path).contextPath("/api").session(session));
    }

    JsonNode body(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString());
    }

    record Csrf(MockHttpSession session, String header, String token) {
    }
}
