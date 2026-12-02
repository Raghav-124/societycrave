package com.oursociety.ai;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/** Applies per-user/global quotas, a small bounded worker pool, request deadlines and a short failure cooldown. */
@Component
public class AiTrafficControl {
    private static final Logger log = LoggerFactory.getLogger(AiTrafficControl.class);
    private static final long WINDOW_MILLIS = 60_000L;
    private static final int MAX_TRACKED_USERS = 20_000;

    private final AiProperties properties;
    private final ConcurrentHashMap<UUID, Window> users = new ConcurrentHashMap<>();
    private final AtomicLong globalWindow = new AtomicLong();
    private final AtomicInteger globalCount = new AtomicInteger();
    private final AtomicInteger consecutiveFailures = new AtomicInteger();
    private final ThreadPoolExecutor workers;
    private volatile long cooldownUntil;

    public AiTrafficControl(AiProperties properties) {
        this.properties = properties;
        ThreadFactory threads = task -> {
            Thread thread = new Thread(task, "societycrave-ai");
            thread.setDaemon(true);
            return thread;
        };
        this.workers = new ThreadPoolExecutor(3, 3, 0L, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(9), threads, new ThreadPoolExecutor.AbortPolicy());
    }

    public <T> Optional<T> invoke(UUID userId, Supplier<T> operation) {
        if (!properties.isEnabled() || userId == null || !allow(userId)) return Optional.empty();
        long now = System.currentTimeMillis();
        if (now < cooldownUntil) return Optional.empty();

        Future<T> future;
        try {
            future = workers.submit(operation::get);
        } catch (RuntimeException rejected) {
            return Optional.empty();
        }
        try {
            T result = future.get(timeoutMillis(properties.getRequestTimeout()), TimeUnit.MILLISECONDS);
            consecutiveFailures.set(0);
            return Optional.ofNullable(result);
        } catch (TimeoutException timeout) {
            future.cancel(true);
            openCooldown();
            log.warn("AI provider request timed out; using deterministic fallback");
            return Optional.empty();
        } catch (InterruptedException interrupted) {
            future.cancel(true);
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (Exception failure) {
            future.cancel(true);
            openCooldown();
            // Provider messages may contain request metadata; keep logs free of prompts and credentials.
            log.warn("AI provider request failed ({}); using deterministic fallback",
                failure.getCause() == null ? failure.getClass().getSimpleName()
                    : failure.getCause().getClass().getSimpleName());
            return Optional.empty();
        }
    }

    private synchronized boolean allow(UUID userId) {
        long now = System.currentTimeMillis();
        if (!users.containsKey(userId) && users.size() >= MAX_TRACKED_USERS) {
            users.entrySet().removeIf(entry -> now - entry.getValue().startedAt > WINDOW_MILLIS);
            if (users.size() >= MAX_TRACKED_USERS) return false;
        }
        AtomicInteger permitted = new AtomicInteger();
        users.compute(userId, (ignored, previous) -> {
            Window window = previous == null || now - previous.startedAt >= WINDOW_MILLIS
                ? new Window(now, new AtomicInteger()) : previous;
            permitted.set(window.count.incrementAndGet());
            return window;
        });
        return permitted.get() <= Math.max(1, properties.getPerUserPerMinute()) && allowGlobal(now);
    }

    private synchronized boolean allowGlobal(long now) {
        if (now - globalWindow.get() >= WINDOW_MILLIS) {
            globalWindow.set(now);
            globalCount.set(0);
        }
        return globalCount.incrementAndGet() <= Math.max(1, properties.getGlobalPerMinute());
    }

    private void openCooldown() {
        if (consecutiveFailures.incrementAndGet() >= 3) {
            cooldownUntil = System.currentTimeMillis() + Math.max(1_000L, properties.getCooldown().toMillis());
            consecutiveFailures.set(0);
        }
    }

    private static long timeoutMillis(Duration duration) {
        return Math.max(100L, Math.min(30_000L, duration == null ? 12_000L : duration.toMillis()));
    }

    @PreDestroy
    void shutdown() { workers.shutdownNow(); }

    private record Window(long startedAt, AtomicInteger count) {}
}
