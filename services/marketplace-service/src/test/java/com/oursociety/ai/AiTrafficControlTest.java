package com.oursociety.ai;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class AiTrafficControlTest {
    @Test
    void disabledAiNeverCallsTheProvider() {
        AiProperties properties = new AiProperties();
        properties.setEnabled(false);
        AiTrafficControl traffic = new AiTrafficControl(properties);
        AtomicBoolean called = new AtomicBoolean();
        try {
            assertTrue(traffic.invoke(UUID.randomUUID(), () -> {
                called.set(true);
                return "unexpected";
            }).isEmpty());
            assertFalse(called.get());
        } finally {
            traffic.shutdown();
        }
    }

    @Test
    void providerFailureReturnsFallbackSignalWithoutLeakingExceptionText() {
        AiProperties properties = new AiProperties();
        properties.setEnabled(true);
        properties.setRequestTimeout(Duration.ofSeconds(1));
        AiTrafficControl traffic = new AiTrafficControl(properties);
        try {
            assertTrue(traffic.invoke(UUID.randomUUID(), () -> {
                throw new IllegalStateException("private prompt and credential material");
            }).isEmpty());
        } finally {
            traffic.shutdown();
        }
    }

    @Test
    void slowProviderIsBoundedAndCancelledForTheCaller() throws Exception {
        AiProperties properties = new AiProperties();
        properties.setEnabled(true);
        properties.setRequestTimeout(Duration.ofMillis(100));
        AiTrafficControl traffic = new AiTrafficControl(properties);
        CountDownLatch started = new CountDownLatch(1);
        long before = System.nanoTime();
        try {
            assertTrue(traffic.invoke(UUID.randomUUID(), () -> {
                started.countDown();
                try { Thread.sleep(5_000L); }
                catch (InterruptedException cancelled) { Thread.currentThread().interrupt(); }
                return "late provider result";
            }).isEmpty());
            assertTrue(started.await(1, TimeUnit.SECONDS));
            assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - before) < 2_000L);
        } finally {
            traffic.shutdown();
        }
    }
}
