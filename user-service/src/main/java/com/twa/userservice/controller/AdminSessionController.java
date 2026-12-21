package com.twa.userservice.controller;

import com.twa.userservice.service.AdminSessionService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/admin/session")
public class AdminSessionController {
    private final AdminSessionService adminSessionService;
    private final boolean secureCookie;

    public AdminSessionController(
        AdminSessionService adminSessionService,
        @Value("${app.admin.cookie-secure:true}") boolean secureCookie
    ) {
        this.adminSessionService = adminSessionService;
        this.secureCookie = secureCookie;
    }

    @GetMapping
    public Map<String, Boolean> getSession(
        @CookieValue(name = AdminSessionService.COOKIE_NAME, required = false) String token
    ) {
        return Map.of("authenticated", adminSessionService.isValidSession(token));
    }

    @PostMapping
    public ResponseEntity<?> createSession(@RequestBody Map<String, Object> body) {
        String username = textValue(body.get("username"));
        String password = textValue(body.get("password"));
        try {
            if (!adminSessionService.validateCredentials(username, password)) {
                return ResponseEntity.status(401).body(Map.of("message", "Incorrect username or password."));
            }
            String token = adminSessionService.createSessionToken();
            return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, sessionCookie(token, AdminSessionService.SESSION_DURATION_SECONDS))
                .body(Map.of("authenticated", true));
        } catch (IllegalStateException exception) {
            return ResponseEntity.status(503).body(Map.of("message", exception.getMessage()));
        }
    }

    @DeleteMapping
    public ResponseEntity<Map<String, Boolean>> deleteSession() {
        return ResponseEntity.ok()
            .header(HttpHeaders.SET_COOKIE, sessionCookie("", 0))
            .body(Map.of("authenticated", false));
    }

    private String sessionCookie(String value, int maxAge) {
        return ResponseCookie.from(AdminSessionService.COOKIE_NAME, value)
            .httpOnly(true)
            .secure(secureCookie)
            .sameSite("Strict")
            .path("/")
            .maxAge(maxAge)
            .build()
            .toString();
    }

    private static String textValue(Object value) {
        return value instanceof String text ? text : "";
    }
}
