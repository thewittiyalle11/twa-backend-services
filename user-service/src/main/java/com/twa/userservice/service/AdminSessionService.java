package com.twa.userservice.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

@Service
public class AdminSessionService {
    public static final String COOKIE_NAME = "twa_admin_session";
    public static final int SESSION_DURATION_SECONDS = 60 * 60 * 8;

    private final String username;
    private final String password;
    private final String sessionSecret;

    public AdminSessionService(
        @Value("${app.admin.username:}") String username,
        @Value("${app.admin.password:}") String password,
        @Value("${app.admin.session-secret:}") String sessionSecret
    ) {
        this.username = username;
        this.password = password;
        this.sessionSecret = sessionSecret;
    }

    public boolean validateCredentials(String suppliedUsername, String suppliedPassword) {
        if (username.isBlank() || password.isBlank() || sessionSecret.isBlank()) {
            throw new IllegalStateException("Set ADMIN_USERNAME, ADMIN_PASSWORD, and ADMIN_SESSION_SECRET to enable admin access.");
        }
        boolean usernameMatches = constantTimeEquals(username, suppliedUsername);
        boolean passwordMatches = constantTimeEquals(password, suppliedPassword);
        return usernameMatches & passwordMatches;
    }

    public String createSessionToken() {
        requireSessionSecret();
        long expiresAt = System.currentTimeMillis() / 1000 + SESSION_DURATION_SECONDS;
        String expiry = Long.toString(expiresAt);
        return expiry + "." + sign(expiry);
    }

    public boolean isValidSession(String token) {
        if (sessionSecret.isBlank() || token == null) {
            return false;
        }
        int separator = token.indexOf('.');
        if (separator < 1 || separator != token.lastIndexOf('.') || token.length() > 256) {
            return false;
        }
        String expiry = token.substring(0, separator);
        if (!expiry.matches("\\d+")) {
            return false;
        }
        try {
            if (Long.parseLong(expiry) <= System.currentTimeMillis() / 1000) {
                return false;
            }
            return constantTimeEquals(sign(expiry), token.substring(separator + 1));
        } catch (NumberFormatException exception) {
            return false;
        }
    }

    private void requireSessionSecret() {
        if (sessionSecret.isBlank()) {
            throw new IllegalStateException("Set ADMIN_SESSION_SECRET to enable admin sessions.");
        }
    }

    private String sign(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(sessionSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to create admin session signature.", exception);
        }
    }

    private static boolean constantTimeEquals(String expected, String supplied) {
        if (supplied == null) {
            return false;
        }
        return MessageDigest.isEqual(
            expected.getBytes(StandardCharsets.UTF_8),
            supplied.getBytes(StandardCharsets.UTF_8)
        );
    }
}
