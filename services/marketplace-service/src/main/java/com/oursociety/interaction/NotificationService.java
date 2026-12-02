package com.oursociety.interaction;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

/** Writes deduplicated inbox events only after callers have confirmed the corresponding marketplace state. */
@Service
public class NotificationService {
    private final JdbcTemplate jdbc;

    public NotificationService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public void create(UUID recipient, String eventKey, String type, String title, String message,
                       String resourceType, UUID resourceId) {
        jdbc.update("""
            INSERT IGNORE INTO societycrave_notifications
            (id, recipient_user_id, event_key, event_type, title, message, resource_type, resource_id, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """, UUID.randomUUID().toString(), recipient.toString(), eventKey, type, title, message,
            resourceType, resourceId.toString(), Instant.now());
    }
}
