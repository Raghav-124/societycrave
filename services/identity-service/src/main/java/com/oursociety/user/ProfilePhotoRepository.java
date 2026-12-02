package com.oursociety.user;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Stores optimized private photo bytes in Identity's durable PostgreSQL database. */
@Repository
public class ProfilePhotoRepository {
    private final JdbcTemplate jdbc;

    public ProfilePhotoRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public void save(UUID userId, byte[] bytes) {
        jdbc.update("""
            INSERT INTO societycrave_user_profile_photos(user_id, content_type, image_data, updated_at)
            VALUES (?, 'image/jpeg', ?, now())
            ON CONFLICT (user_id) DO UPDATE SET content_type = EXCLUDED.content_type,
                image_data = EXCLUDED.image_data, updated_at = now()
            """, userId, bytes);
    }

    public Optional<StoredPhoto> find(UUID userId) {
        return jdbc.query("SELECT image_data, updated_at FROM societycrave_user_profile_photos WHERE user_id = ?",
            result -> result.next() ? Optional.of(new StoredPhoto(result.getBytes("image_data"), result.getTimestamp("updated_at").toInstant())) : Optional.empty(), userId);
    }

    public Optional<Instant> updatedAt(UUID userId) {
        return jdbc.query("SELECT updated_at FROM societycrave_user_profile_photos WHERE user_id = ?",
            result -> result.next() ? Optional.of(result.getTimestamp("updated_at").toInstant()) : Optional.empty(), userId);
    }

    public void delete(UUID userId) {
        jdbc.update("DELETE FROM societycrave_user_profile_photos WHERE user_id = ?", userId);
    }

    public record StoredPhoto(byte[] bytes, Instant updatedAt) {}
}
