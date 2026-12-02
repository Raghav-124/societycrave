package com.oursociety.chef;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "societycrave_chefs", uniqueConstraints =
    @UniqueConstraint(name = "uk_sc_marketplace_chef_user", columnNames = "user_id"))
public class Chef {
    @Id @GeneratedValue(strategy = GenerationType.UUID) @JdbcTypeCode(SqlTypes.CHAR)
    private UUID id;
    @JdbcTypeCode(SqlTypes.CHAR) @Column(name = "user_id", nullable = false, length = 36)
    private UUID userId;
    @JdbcTypeCode(SqlTypes.CHAR) @Column(name = "society_id", nullable = false, length = 36)
    private UUID societyId;
    @Column(name = "display_name", nullable = false, length = 255) private String displayName;
    @Column(name = "profile_photo_url", length = 2048) private String profilePhotoUrl;
    @Column(nullable = false, length = 2000) private String bio;
    @Column(name = "cuisine_specialties", nullable = false, length = 1000) private String cuisineSpecialties;
    @Column(name = "food_categories", nullable = false, length = 1000) private String foodCategories;
    @Column(name = "pickup_instructions", nullable = false, length = 1000) private String pickupInstructions;
    @Column(nullable = false) private Instant createdAt = Instant.now();
    @Column(nullable = false) private Instant updatedAt = Instant.now();
    @Column(name = "photo_updated_at") private Instant photoUpdatedAt;

    protected Chef() {}

    public Chef(UUID userId, UUID societyId, String displayName, String profilePhotoUrl, String bio,
                String cuisineSpecialties, String foodCategories, String pickupInstructions) {
        this.userId = userId;
        this.societyId = societyId;
        this.displayName = displayName;
        this.profilePhotoUrl = profilePhotoUrl;
        this.bio = bio;
        this.cuisineSpecialties = cuisineSpecialties;
        this.foodCategories = foodCategories;
        this.pickupInstructions = pickupInstructions;
    }

    public UUID getId(){return id;}
    public UUID getUserId(){return userId;}
    public UUID getSocietyId(){return societyId;}
    public String getDisplayName(){return displayName;}
    public String getProfilePhotoUrl(){return profilePhotoUrl;}
    public String getBio(){return bio;}
    public String getCuisineSpecialties(){return cuisineSpecialties;}
    public String getFoodCategories(){return foodCategories;}
    public String getPickupInstructions(){return pickupInstructions;}
    public Instant getCreatedAt(){return createdAt;}
    public Instant getPhotoUpdatedAt(){return photoUpdatedAt;}

    public void update(String displayName, String profilePhotoUrl, String bio, String cuisineSpecialties,
                       String foodCategories, String pickupInstructions) {
        this.displayName = displayName;
        this.profilePhotoUrl = profilePhotoUrl;
        this.bio = bio;
        this.cuisineSpecialties = cuisineSpecialties;
        this.foodCategories = foodCategories;
        this.pickupInstructions = pickupInstructions;
        this.updatedAt = Instant.now();
    }
}
