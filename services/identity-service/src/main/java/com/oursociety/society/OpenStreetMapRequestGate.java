package com.oursociety.society;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

/** Enforces a conservative process-wide request interval for public OSM data services. */
@Component
public class OpenStreetMapRequestGate {
    private static final long MIN_INTERVAL_NANOS = 1_000_000_000L;
    private long nextAllowedAt;

    public synchronized boolean tryAcquire() {
        long now = System.nanoTime();
        if (now < nextAllowedAt) return false;
        nextAllowedAt = now + MIN_INTERVAL_NANOS;
        return true;
    }

    /** Waits only for an explicit reverse lookup; callers still abandon work instead of queueing indefinitely. */
    public synchronized boolean tryAcquire(Duration maximumWait) {
        long deadline = System.nanoTime() + maximumWait.toNanos();
        while (true) {
            long now = System.nanoTime();
            long untilAvailable = nextAllowedAt - now;
            if (untilAvailable <= 0) {
                nextAllowedAt = now + MIN_INTERVAL_NANOS;
                return true;
            }
            long remaining = deadline - now;
            if (remaining <= 0) return false;
            try {
                TimeUnit.NANOSECONDS.timedWait(this, Math.min(untilAvailable, remaining));
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
    }
}
