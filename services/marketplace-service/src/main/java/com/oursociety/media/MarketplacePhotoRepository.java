package com.oursociety.media;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Keeps photo bytes in Marketplace's own MySQL database, separate from listing and chef JSON. */
@Repository
public class MarketplacePhotoRepository {
    private final JdbcTemplate jdbc;

    public MarketplacePhotoRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Transactional
    public void saveChef(UUID chefId, byte[] bytes) {
        jdbc.update("INSERT INTO societycrave_chef_photos(chef_id,content_type,image_data,updated_at) VALUES (?,'image/jpeg',?,now()) " +
            "ON DUPLICATE KEY UPDATE content_type='image/jpeg',image_data=VALUES(image_data),updated_at=now()", chefId.toString(), bytes);
        jdbc.update("UPDATE societycrave_chefs SET photo_updated_at=now() WHERE id=?", chefId.toString());
    }

    @Transactional
    public void saveListing(UUID listingId, byte[] bytes) {
        jdbc.update("INSERT INTO societycrave_listing_photos(listing_id,content_type,image_data,updated_at) VALUES (?,'image/jpeg',?,now()) " +
            "ON DUPLICATE KEY UPDATE content_type='image/jpeg',image_data=VALUES(image_data),updated_at=now()", listingId.toString(), bytes);
        jdbc.update("UPDATE societycrave_listings SET photo_updated_at=now() WHERE id=?", listingId.toString());
    }

    public Optional<StoredPhoto> chefPhoto(UUID chefId) { return find("societycrave_chef_photos", "chef_id", chefId); }
    public Optional<StoredPhoto> listingPhoto(UUID listingId) { return find("societycrave_listing_photos", "listing_id", listingId); }

    @Transactional
    public void deleteChef(UUID chefId) {
        jdbc.update("DELETE FROM societycrave_chef_photos WHERE chef_id=?", chefId.toString());
        jdbc.update("UPDATE societycrave_chefs SET photo_updated_at=NULL WHERE id=?", chefId.toString());
    }

    @Transactional
    public void deleteListing(UUID listingId) {
        jdbc.update("DELETE FROM societycrave_listing_photos WHERE listing_id=?", listingId.toString());
        jdbc.update("UPDATE societycrave_listings SET photo_updated_at=NULL WHERE id=?", listingId.toString());
    }

    private Optional<StoredPhoto> find(String table, String key, UUID id) {
        // Table and key names are constants at the only call sites; all values remain bound parameters.
        return jdbc.query("SELECT image_data,updated_at FROM " + table + " WHERE " + key + "=?", result ->
            result.next() ? Optional.of(new StoredPhoto(result.getBytes("image_data"), result.getTimestamp("updated_at").toInstant())) : Optional.empty(), id.toString());
    }

    public record StoredPhoto(byte[] bytes, Instant updatedAt) {}
}
