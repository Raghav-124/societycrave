package com.oursociety.listing;

import com.oursociety.chef.Chef;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Index;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

/** Inventory counts are cumulative: available stock is total stock minus reserved and fulfilled portions. */
@Entity
@Table(name = "societycrave_listings", indexes =
    @Index(name = "idx_sc_marketplace_listing_society_status", columnList = "society_id,status"))
public class Listing {
    @Id @GeneratedValue(strategy = GenerationType.UUID) @JdbcTypeCode(SqlTypes.CHAR)
    private UUID id;
    @ManyToOne(optional = false, fetch = FetchType.LAZY) @JoinColumn(name = "chef_id", nullable = false)
    private Chef chef;
    @JdbcTypeCode(SqlTypes.CHAR) @Column(name = "society_id", nullable = false, length = 36)
    private UUID societyId;
    @Column(nullable = false, length = 255) private String title;
    @Column(nullable = false, length = 2000) private String description;
    @Column(name = "price_paise", nullable = false) private int pricePaise;
    @Column(name = "inventory_quantity", nullable = false) private int inventoryQuantity;
    @Column(name = "reserved_quantity", nullable = false) private int reservedQuantity;
    @Column(name = "fulfilled_quantity", nullable = false) private int fulfilledQuantity;
    @Column(name = "pickup_instructions", length = 1000) private String pickupInstructions;
    @Column(name = "food_category", nullable = false, length = 32) private String foodCategory = "OTHER";
    @Enumerated(EnumType.STRING) @Column(name = "food_type", nullable = false, length = 24) private FoodType foodType = FoodType.UNSPECIFIED;
    @Column(length = 120) private String cuisine;
    @Column(length = 2000) private String ingredients;
    @Column(name = "allergen_information", length = 1000) private String allergenInformation;
    @Column(name = "pickup_available_from") private LocalTime pickupAvailableFrom;
    @Column(name = "pickup_available_until") private LocalTime pickupAvailableUntil;
    @Column(name = "photo_updated_at") private Instant photoUpdatedAt;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32) private Status status = Status.INACTIVE;
    @Column(nullable = false) private Instant createdAt = Instant.now();
    @Column(nullable = false) private Instant updatedAt = Instant.now();

    protected Listing() {}

    public Listing(Chef chef, String title, String description, int pricePaise, int availableQuantity,
                   String pickupInstructions) {
        this.chef = chef;
        this.societyId = chef.getSocietyId();
        this.title = title;
        this.description = description;
        this.pricePaise = pricePaise;
        this.inventoryQuantity = availableQuantity;
        this.pickupInstructions = pickupInstructions;
    }

    public Listing(Chef chef, String title, String description, int pricePaise, int availableQuantity,
                   String pickupInstructions, String foodCategory, FoodType foodType, String cuisine,
                   String ingredients, String allergenInformation, LocalTime pickupAvailableFrom,
                   LocalTime pickupAvailableUntil) {
        this(chef, title, description, pricePaise, availableQuantity, pickupInstructions);
        this.foodCategory = foodCategory == null ? "OTHER" : foodCategory;
        this.foodType = foodType == null ? FoodType.UNSPECIFIED : foodType;
        this.cuisine = cuisine;
        this.ingredients = ingredients;
        this.allergenInformation = allergenInformation;
        this.pickupAvailableFrom = pickupAvailableFrom;
        this.pickupAvailableUntil = pickupAvailableUntil;
    }

    public UUID getId(){return id;}
    public Chef getChef(){return chef;}
    public UUID getSocietyId(){return societyId;}
    public String getTitle(){return title;}
    public String getDescription(){return description;}
    public int getPricePaise(){return pricePaise;}
    public int getAvailableQuantity(){return inventoryQuantity - reservedQuantity - fulfilledQuantity;}
    public int getReservedQuantity(){return reservedQuantity;}
    public String getPickupInstructions(){return pickupInstructions;}
    public Status getStatus(){return status;}
    public Instant getCreatedAt(){return createdAt;}
    public String getFoodCategory(){return foodCategory;}
    public FoodType getFoodType(){return foodType;}
    public String getCuisine(){return cuisine;}
    public String getIngredients(){return ingredients;}
    public String getAllergenInformation(){return allergenInformation;}
    public LocalTime getPickupAvailableFrom(){return pickupAvailableFrom;}
    public LocalTime getPickupAvailableUntil(){return pickupAvailableUntil;}
    public Instant getPhotoUpdatedAt(){return photoUpdatedAt;}

    public void update(String title, String description, int pricePaise, int availableQuantity, String pickupInstructions) {
        long committed = (long) reservedQuantity + fulfilledQuantity;
        long newInventory = committed + availableQuantity;
        if (newInventory > Integer.MAX_VALUE) throw new IllegalArgumentException("Inventory is too large");
        this.title = title;
        this.description = description;
        this.pricePaise = pricePaise;
        this.inventoryQuantity = (int) newInventory;
        this.pickupInstructions = pickupInstructions;
        this.updatedAt = Instant.now();
    }

    public void updateFoodDetails(String foodCategory, FoodType foodType, String cuisine, String ingredients,
                                  String allergenInformation, LocalTime pickupAvailableFrom,
                                  LocalTime pickupAvailableUntil) {
        this.foodCategory = foodCategory;
        this.foodType = foodType;
        this.cuisine = cuisine;
        this.ingredients = ingredients;
        this.allergenInformation = allergenInformation;
        this.pickupAvailableFrom = pickupAvailableFrom;
        this.pickupAvailableUntil = pickupAvailableUntil;
        this.updatedAt = Instant.now();
    }

    public void setStatus(Status status){this.status = status; this.updatedAt = Instant.now();}

    public void reserve(int quantity) {
        if (quantity < 1 || getAvailableQuantity() < quantity) {
            throw new IllegalStateException("Insufficient available portions");
        }
        reservedQuantity = Math.addExact(reservedQuantity, quantity);
        updatedAt = Instant.now();
    }

    public void releaseReserved(int quantity) {
        if (quantity < 1 || reservedQuantity < quantity) throw new IllegalStateException("Invalid reservation release");
        reservedQuantity -= quantity;
        updatedAt = Instant.now();
    }

    public void complete(int quantity) {
        if (quantity < 1 || reservedQuantity < quantity) throw new IllegalStateException("Invalid reservation completion");
        reservedQuantity -= quantity;
        fulfilledQuantity = Math.addExact(fulfilledQuantity, quantity);
        updatedAt = Instant.now();
    }

    public enum Status { ACTIVE, INACTIVE }
    public enum FoodType { VEGETARIAN, NON_VEGETARIAN, UNSPECIFIED }
}
