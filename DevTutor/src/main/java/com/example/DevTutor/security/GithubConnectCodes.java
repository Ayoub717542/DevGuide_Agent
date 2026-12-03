package com.example.DevTutor.security;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class GithubConnectCodes {

    public static final String COOKIE_NAME = "github_connect";
    static final Duration LIFETIME = Duration.ofMinutes(5);
    private static final String COOKIE_PATH = "/login/oauth2/code";

    private final SecureRandom random = new SecureRandom();
    private final Map<String, Pending> pending = new ConcurrentHashMap<>();
    private final Clock clock;

    private record Pending(Long userId, Instant createdAt) {
    }

    public GithubConnectCodes() {
        this(Clock.systemUTC());
    }

    GithubConnectCodes(Clock clock) {
        this.clock = clock;
    }

    public ResponseCookie create(Long userId) {
        Instant now = clock.instant();
        pending.values().removeIf(code -> expired(code, now));
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String code = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        pending.put(code, new Pending(userId, now));
        return cookie(code, LIFETIME);
    }

    public boolean present(HttpServletRequest request) {
        return WebUtils.getCookie(request, COOKIE_NAME) != null;
    }

    public Optional<Long> consume(HttpServletRequest request) {
        Cookie cookie = WebUtils.getCookie(request, COOKIE_NAME);
        if (cookie == null || cookie.getValue() == null) {
            return Optional.empty();
        }
        Pending code = pending.remove(cookie.getValue());
        if (code == null || expired(code, clock.instant())) {
            return Optional.empty();
        }
        return Optional.of(code.userId());
    }

    public ResponseCookie clearCookie() {
        return cookie("", Duration.ZERO);
    }

    private static boolean expired(Pending code, Instant now) {
        return !now.isBefore(code.createdAt().plus(LIFETIME));
    }

    private static ResponseCookie cookie(String value, Duration maxAge) {
        return ResponseCookie.from(COOKIE_NAME, value)
                .httpOnly(true)
                .secure(true)
                .sameSite("Lax")
                .path(COOKIE_PATH)
                .maxAge(maxAge)
                .build();
    }
}
