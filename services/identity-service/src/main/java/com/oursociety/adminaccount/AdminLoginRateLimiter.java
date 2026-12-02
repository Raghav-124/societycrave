package com.oursociety.adminaccount;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/** Bounded process-local throttling; the source address comes from the socket, never forwarded headers. */
@Component
public class AdminLoginRateLimiter {
    private static final int MAX_KEYS = 5_000;
    private static final int MAX_FAILURES = 5;
    private static final Duration WINDOW = Duration.ofMinutes(15);
    private final Map<String, Window> attempts = new LinkedHashMap<>(128, .75f, true);

    public synchronized void check(String username, String remoteAddress) {
        String key = key(username, remoteAddress);
        Window window = attempts.get(key);
        if (window != null && window.blockedUntil != null && window.blockedUntil.isAfter(Instant.now())) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Sign-in temporarily unavailable");
        }
    }

    public synchronized void failed(String username, String remoteAddress) {
        String key = key(username, remoteAddress);
        Instant now = Instant.now();
        Window window = attempts.computeIfAbsent(key, ignored -> new Window());
        if (window.blockedUntil != null && window.blockedUntil.isBefore(now)) window.failures = 0;
        window.failures++;
        if (window.failures >= MAX_FAILURES) window.blockedUntil = now.plus(WINDOW);
        while (attempts.size() > MAX_KEYS) attempts.remove(attempts.keySet().iterator().next());
    }

    public synchronized void succeeded(String username, String remoteAddress) {
        attempts.remove(key(username, remoteAddress));
    }

    private static String key(String username, String address) {
        return (username == null ? "" : username.toLowerCase(java.util.Locale.ROOT)) + "|" + (address == null ? "" : address);
    }

    private static final class Window { private int failures; private Instant blockedUntil; }
}
