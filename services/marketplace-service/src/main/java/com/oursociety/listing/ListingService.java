package com.oursociety.listing;

import com.oursociety.chef.Chef;
import com.oursociety.chef.ChefService;
import com.oursociety.identity.IdentityClient;
import com.oursociety.order.FoodOrderRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;
import java.time.LocalTime;
import java.util.Set;

@Service
public class ListingService {
    private final ListingRepository listings;
    private final ChefService chefs;
    private final IdentityClient identity;
    private final FoodOrderRepository orders;

    public ListingService(ListingRepository listings, ChefService chefs, IdentityClient identity,
                          FoodOrderRepository orders) {
        this.listings = listings;
        this.chefs = chefs;
        this.identity = identity;
        this.orders = orders;
    }

    @Transactional
    public Listing create(UUID userId, String title, String description, int pricePaise, int availableQuantity,
                          String pickupInstructions) {
        return create(userId, title, description, pricePaise, availableQuantity, pickupInstructions,
            "OTHER", Listing.FoodType.UNSPECIFIED, null, null, null, null, null);
    }

    /** Validates food metadata alongside price and portions before storing the chef's listing. */
    @Transactional
    public Listing create(UUID userId, String title, String description, int pricePaise, int availableQuantity,
                          String pickupInstructions, String foodCategory, Listing.FoodType foodType, String cuisine,
                          String ingredients, String allergenInformation, LocalTime pickupAvailableFrom,
                          LocalTime pickupAvailableUntil) {
        Chef chef = chefs.requireOwnedActiveChef(userId);
        validate(title, description, pricePaise, availableQuantity, pickupInstructions, foodCategory, foodType,
            cuisine, ingredients, allergenInformation, pickupAvailableFrom, pickupAvailableUntil);
        return listings.save(new Listing(chef, clean(title), clean(description), pricePaise, availableQuantity,
            cleanNullable(pickupInstructions), foodCategory, foodType, cleanNullable(cuisine), cleanNullable(ingredients),
            cleanNullable(allergenInformation), pickupAvailableFrom, pickupAvailableUntil));
    }

    @Transactional(readOnly = true)
    public List<Listing> discover(UUID userId, UUID societyId) {
        identity.requireActiveMembership(userId, societyId);
        // A resident may also own a chef profile; their own menu remains in My Listings,
        // but cannot be presented as food they may order from the resident marketplace.
        return listings.findAllBySocietyIdAndStatus(societyId, Listing.Status.ACTIVE).stream()
            .filter(listing -> !listing.getChef().getUserId().equals(userId))
            .toList();
    }

    @Transactional(readOnly = true)
    public List<Listing> mine(UUID userId) {
        return listings.findAllByChef(chefs.requireOwnedActiveChef(userId));
    }

    @Transactional
    public Listing update(UUID userId, UUID listingId, String title, String description, int pricePaise,
                          int availableQuantity, String pickupInstructions) {
        Chef chef = chefs.requireOwnedActiveChef(userId);
        Listing listing = ownedListing(chef, listingId);
        validate(title, description, pricePaise, availableQuantity, pickupInstructions);
        listing.update(clean(title), clean(description), pricePaise, availableQuantity, cleanNullable(pickupInstructions));
        return listing;
    }

    @Transactional
    public Listing update(UUID userId, UUID listingId, String title, String description, int pricePaise,
                          int availableQuantity, String pickupInstructions, String foodCategory,
                          Listing.FoodType foodType, String cuisine, String ingredients, String allergenInformation,
                          LocalTime pickupAvailableFrom, LocalTime pickupAvailableUntil) {
        Chef chef = chefs.requireOwnedActiveChef(userId);
        Listing listing = ownedListing(chef, listingId);
        validate(title, description, pricePaise, availableQuantity, pickupInstructions, foodCategory, foodType,
            cuisine, ingredients, allergenInformation, pickupAvailableFrom, pickupAvailableUntil);
        listing.update(clean(title), clean(description), pricePaise, availableQuantity, cleanNullable(pickupInstructions));
        listing.updateFoodDetails(foodCategory, foodType, cleanNullable(cuisine), cleanNullable(ingredients),
            cleanNullable(allergenInformation), pickupAvailableFrom, pickupAvailableUntil);
        return listing;
    }

    /**
     * Returns only a listing owned by the current active chef before a photo mutation.
     * The ownership lookup uses the listing write lock, so this method must not run
     * inside a read-only transaction on MySQL.
     */
    @Transactional
    public Listing requireOwnedForPhoto(UUID userId, UUID listingId) {
        return ownedListing(chefs.requireOwnedActiveChef(userId), listingId);
    }

    @Transactional
    public Listing setActive(UUID userId, UUID listingId, boolean active) {
        Chef chef = chefs.requireOwnedActiveChef(userId);
        Listing listing = ownedListing(chef, listingId);
        if (active && listing.getAvailableQuantity() == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Add available portions before publishing");
        }
        listing.setStatus(active ? Listing.Status.ACTIVE : Listing.Status.INACTIVE);
        return listing;
    }

    @Transactional
    public void deleteUnused(UUID userId, UUID listingId) {
        Chef chef = chefs.requireOwnedActiveChef(userId);
        Listing listing = ownedListing(chef, listingId);
        if (listing.getStatus() != Listing.Status.INACTIVE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Deactivate a listing before deleting it");
        }
        if (listing.getReservedQuantity() > 0 || orders.existsByListing_Id(listingId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Listings with order history cannot be deleted");
        }
        listings.delete(listing);
    }

    @Transactional
    public Listing deactivateByAdmin(UUID listingId) {
        Listing listing = listings.findByIdForUpdate(listingId).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing not found"));
        listing.setStatus(Listing.Status.INACTIVE);
        return listing;
    }

    @Transactional(readOnly = true)
    public Listing requireListing(UUID listingId) {
        return listings.findById(listingId).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing not found"));
    }

    private Listing ownedListing(Chef chef, UUID listingId) {
        Listing listing = listings.findByIdForUpdate(listingId).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing not found"));
        if (!listing.getChef().getId().equals(chef.getId()) || !listing.getSocietyId().equals(chef.getSocietyId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing not found");
        }
        return listing;
    }

    private static void validate(String title, String description, int pricePaise, int availableQuantity,
                                 String pickupInstructions) {
        if (title == null || title.isBlank() || title.trim().length() > 255) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Title is required and must be at most 255 characters");
        }
        if (description == null || description.isBlank() || description.trim().length() > 2000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Description is required and must be at most 2000 characters");
        }
        if (pricePaise < 1) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Price must be positive");
        if (availableQuantity < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Available quantity cannot be negative");
        if (pickupInstructions != null && pickupInstructions.length() > 1000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Pickup instructions are too long");
        }
    }

    private static void validate(String title, String description, int pricePaise, int availableQuantity,
                                 String pickupInstructions, String category, Listing.FoodType foodType,
                                 String cuisine, String ingredients, String allergens, LocalTime pickupFrom,
                                 LocalTime pickupUntil) {
        validate(title, description, pricePaise, availableQuantity, pickupInstructions);
        Set<String> categories = Set.of("BREAKFAST", "MEALS", "THALI", "SNACKS", "DESSERTS", "BAKERY", "BEVERAGES", "OTHER");
        if (category == null || !categories.contains(category) || foodType == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a supported food category and dietary type");
        }
        if (cuisine != null && cuisine.length() > 120 || ingredients != null && ingredients.length() > 2000
            || allergens != null && allergens.length() > 1000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Food details exceed the supported length");
        }
        if ((pickupFrom == null) != (pickupUntil == null) || pickupFrom != null && !pickupUntil.isAfter(pickupFrom)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Pickup availability needs an end time after its start time");
        }
    }

    private static String clean(String value) { return value.trim(); }
    private static String cleanNullable(String value) {
        if (value == null) return null;
        String cleaned = value.trim();
        return cleaned.isBlank() ? null : cleaned;
    }
}
