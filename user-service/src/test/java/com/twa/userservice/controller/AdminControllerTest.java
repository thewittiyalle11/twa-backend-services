package com.twa.userservice.controller;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.ActiveProfiles;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
        "app.admin.username=test-admin",
        "app.admin.password=test-password",
        "app.admin.session-secret=test-session-secret",
        "app.admin.cookie-secure=false"
    }
)
@ActiveProfiles("dev")
@AutoConfigureMockMvc
class AdminControllerTest {
    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void createsSignedAdminSessionAndProtectsAdminEndpoints() throws Exception {
        ResponseEntity<JsonNode> unauthenticated = restTemplate.getForEntity("/api/admin/users", JsonNode.class);
        assertThat(unauthenticated.getStatusCode().value()).isEqualTo(401);
        assertThat(unauthenticated.getBody().path("message").asText()).isEqualTo("Admin sign-in is required.");

        mockMvc.perform(post("/api/admin/session")
                .contentType(APPLICATION_JSON)
                .content("{\"username\":\"test-admin\",\"password\":\"incorrect\"}"))
            .andExpect(status().isUnauthorized());

        ResponseEntity<JsonNode> login = restTemplate.postForEntity(
            "/api/admin/session",
            Map.of("username", "test-admin", "password", "test-password"),
            JsonNode.class
        );
        assertThat(login.getStatusCode().value()).isEqualTo(200);
        assertThat(login.getBody().path("authenticated").asBoolean()).isTrue();

        String cookie = login.getHeaders().getFirst(HttpHeaders.SET_COOKIE);
        assertThat(cookie).contains("twa_admin_session=").contains("HttpOnly").contains("SameSite=Strict");
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.COOKIE, cookie.substring(0, cookie.indexOf(';')));

        ResponseEntity<JsonNode> session = restTemplate.exchange(
            "/api/admin/session", org.springframework.http.HttpMethod.GET, new HttpEntity<>(headers), JsonNode.class
        );
        assertThat(session.getBody().path("authenticated").asBoolean()).isTrue();

        ResponseEntity<JsonNode> categories = restTemplate.exchange(
            "/api/public/categories", org.springframework.http.HttpMethod.GET, HttpEntity.EMPTY, JsonNode.class
        );
        assertThat(categories.getStatusCode().value()).isEqualTo(200);
        assertThat(categories.getBody().isArray()).isTrue();

        ResponseEntity<JsonNode> adminUsers = restTemplate.exchange(
            "/api/admin/users", org.springframework.http.HttpMethod.GET, new HttpEntity<>(headers), JsonNode.class
        );
        assertThat(adminUsers.getStatusCode().value()).isEqualTo(200);
        assertThat(adminUsers.getBody().isArray()).isTrue();
    }

    @Test
    void reportsUnauthenticatedSessionWithoutCookie() {
        ResponseEntity<JsonNode> response = restTemplate.getForEntity("/api/admin/session", JsonNode.class);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody().path("authenticated").asBoolean()).isFalse();
    }

    @Test
    void allowsAdminPanelCorsPreflightForAdminSession() throws Exception {
        mockMvc.perform(options("/api/admin/session")
                .header(HttpHeaders.ORIGIN, "http://localhost:3002")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "content-type"))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:3002"));
    }

    @Test
    void createsAdminBannerAndExposesPublicReadRoute() {
        String cookie = loginCookie();
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.COOKIE, cookie);
        Map<String, Object> input = Map.of(
            "title", "Admin API test banner",
            "type", "image",
            "mediaUrl", "https://example.com/admin-api-test.jpg",
            "sortOrder", 0
        );

        ResponseEntity<JsonNode> created = restTemplate.postForEntity(
            "/api/admin/banners", new HttpEntity<>(input, headers), JsonNode.class
        );
        assertThat(created.getStatusCode().value()).isEqualTo(201);
        String id = created.getBody().path("id").asText();
        assertThat(id).isNotBlank();
        try {
            ResponseEntity<JsonNode> publicBanners = restTemplate.getForEntity("/api/public/banners", JsonNode.class);
            assertThat(publicBanners.getStatusCode().value()).isEqualTo(200);
            assertThat(publicBanners.getBody().toString()).contains(id);

            ResponseEntity<JsonNode> adminProducts = restTemplate.exchange(
                "/api/admin/products", org.springframework.http.HttpMethod.GET, new HttpEntity<>(headers), JsonNode.class
            );
            assertThat(adminProducts.getStatusCode().value()).isEqualTo(200);
            assertThat(adminProducts.getBody().isArray()).isTrue();
        } finally {
            jdbcTemplate.update("DELETE FROM banners WHERE id = ?", id);
        }
    }

    private String loginCookie() {
        ResponseEntity<JsonNode> login = restTemplate.postForEntity(
            "/api/admin/session",
            Map.of("username", "test-admin", "password", "test-password"),
            JsonNode.class
        );
        assertThat(login.getStatusCode().value()).isEqualTo(200);
        String cookie = login.getHeaders().getFirst(HttpHeaders.SET_COOKIE);
        assertThat(cookie).isNotNull();
        return cookie.substring(0, cookie.indexOf(';'));
    }
}
