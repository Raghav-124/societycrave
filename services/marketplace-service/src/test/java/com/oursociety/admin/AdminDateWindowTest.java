package com.oursociety.admin;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;

class AdminDateWindowTest {
    @Test
    void customWindowUsesUtcExclusiveEndAndRejectsFutureOrUnboundedRanges() {
        LocalDate from = LocalDate.now(ZoneOffset.UTC).minusDays(1);
        AdminDateWindow window = AdminDateWindow.of(from, from, false);
        assertEquals(from.atStartOfDay(ZoneOffset.UTC).toInstant(), window.fromInclusive());
        assertEquals(from.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant(), window.toExclusive());
        assertThrows(RuntimeException.class, () -> AdminDateWindow.of(from, null, false));
        assertThrows(RuntimeException.class, () -> AdminDateWindow.of(from, from.minusDays(1), false));
        assertThrows(RuntimeException.class, () -> AdminDateWindow.of(from, from.plusDays(366), false));
    }

    @Test
    void allTimeIsExplicitAndTrendSeriesHasARecentBound() {
        AdminDateWindow window = AdminDateWindow.of(null, null, true);
        assertTrue(window.allTime());
        assertNull(window.fromInclusive());
        assertTrue(window.trendFrom().isBefore(java.time.Instant.now()));
        assertThrows(RuntimeException.class, () -> AdminDateWindow.of(LocalDate.now(ZoneOffset.UTC), null, true));
    }
}
