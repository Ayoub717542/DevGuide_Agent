package com.example.DevTutor.security;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseCookie;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GithubConnectCodesTest {

    private final MovingClock clock = new MovingClock();
    private final GithubConnectCodes codes = new GithubConnectCodes(clock);

    @Test
    void cookieIsHttpOnlySecureAndShortLived() {
        ResponseCookie cookie = codes.create(7L);

        assertTrue(cookie.isHttpOnly());
        assertTrue(cookie.isSecure());
        assertEquals("Lax", cookie.getSameSite());
        assertEquals("/login/oauth2/code", cookie.getPath());
        assertEquals(Duration.ofMinutes(5), cookie.getMaxAge());
        assertEquals(43, cookie.getValue().length());
    }

    @Test
    void codeWorksOnlyOnce() {
        MockHttpServletRequest request = requestWith(codes.create(7L));

        assertEquals(Optional.of(7L), codes.consume(request));
        assertEquals(Optional.empty(), codes.consume(request));
    }

    @Test
    void codeExpiresAfterFiveMinutes() {
        MockHttpServletRequest request = requestWith(codes.create(7L));
        clock.advance(Duration.ofMinutes(5));

        assertEquals(Optional.empty(), codes.consume(request));
    }

    @Test
    void unknownOrMissingCookieGivesNoUser() {
        MockHttpServletRequest unknown = new MockHttpServletRequest();
        unknown.setCookies(new Cookie(GithubConnectCodes.COOKIE_NAME, "made-up"));

        assertEquals(Optional.empty(), codes.consume(unknown));
        assertEquals(Optional.empty(), codes.consume(new MockHttpServletRequest()));
    }

    @Test
    void parallelUseLetsOnlyOneRequestThrough() throws Exception {
        MockHttpServletRequest request = requestWith(codes.create(7L));
        int threads = 8;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<Optional<Long>>> results = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                Callable<Optional<Long>> task = () -> {
                    start.await();
                    return codes.consume(request);
                };
                results.add(pool.submit(task));
            }
            start.countDown();

            int successes = 0;
            for (Future<Optional<Long>> result : results) {
                if (result.get().isPresent()) {
                    successes++;
                }
            }
            assertEquals(1, successes);
        } finally {
            pool.shutdownNow();
        }
    }

    private static MockHttpServletRequest requestWith(ResponseCookie cookie) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie(cookie.getName(), cookie.getValue()));
        return request;
    }

    private static final class MovingClock extends Clock {
        private Instant now = Instant.parse("2026-12-02T10:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
