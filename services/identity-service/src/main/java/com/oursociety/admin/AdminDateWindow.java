package com.oursociety.admin;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

/** Validates dashboard periods and uses UTC day boundaries consistently across both services. */
record AdminDateWindow(Instant fromInclusive, Instant toExclusive, Instant trendFrom, boolean allTime) {
    static AdminDateWindow of(LocalDate from, LocalDate to, boolean allTime) {
        Instant now = Instant.now();
        LocalDate today = now.atZone(ZoneOffset.UTC).toLocalDate();
        if (allTime) {
            if (from != null || to != null) throw badRequest("Choose all time or a date range, not both");
            return new AdminDateWindow(null, null, today.minusDays(364).atStartOfDay(ZoneOffset.UTC).toInstant(), true);
        }
        if ((from == null) != (to == null)) throw badRequest("Both from and to dates are required");
        LocalDate start = from == null ? today.minusDays(29) : from;
        LocalDate end = to == null ? today : to;
        if (end.isBefore(start) || ChronoUnit.DAYS.between(start, end) > 365 || end.isAfter(today)) {
            throw badRequest("Date range must be ordered, end no later than today, and no longer than 366 days");
        }
        Instant startInstant = start.atStartOfDay(ZoneOffset.UTC).toInstant();
        return new AdminDateWindow(startInstant, end.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant(), startInstant, false);
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
