package com.oursociety.listing;

import com.oursociety.security.CurrentUserService;
import com.oursociety.customization.CustomizationService;
import org.springframework.beans.factory.annotation.Autowired;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.time.LocalTime;

@RestController
@RequestMapping("/api/listings")
public class ListingController {
    private final ListingService listings;
    private final CurrentUserService currentUser;
    private final CustomizationService customizations;

    @Autowired
    public ListingController(ListingService listings, CurrentUserService currentUser, CustomizationService customizations) {
        this.listings = listings;
        this.currentUser = currentUser;
        this.customizations = customizations;
    }

    public ListingController(ListingService listings, CurrentUserService currentUser) {
        this(listings,currentUser,null);
    }

    @PostMapping
    ListingResponse create(Authentication authentication, @Valid @RequestBody ListingRequest request) {
        return ListingResponse.from(listings.create(currentUser.requireUserId(authentication), request.title(),
            request.description(), request.pricePaise(), request.availableQuantity(), request.pickupInstructions(),
            request.foodCategory() == null ? "OTHER" : request.foodCategory(),
            request.foodType() == null ? Listing.FoodType.UNSPECIFIED : request.foodType(), request.cuisine(),
            request.ingredients(), request.allergenInformation(), request.pickupAvailableFrom(), request.pickupAvailableUntil()));
    }

    @GetMapping("/discover")
    List<ListingResponse> discover(Authentication authentication, @RequestParam UUID societyId) {
        return listings.discover(currentUser.requireUserId(authentication), societyId).stream()
            .map(ListingResponse::from).toList();
    }

    @GetMapping("/mine")
    List<ListingResponse> mine(Authentication authentication) {
        return listings.mine(currentUser.requireUserId(authentication)).stream().map(ListingResponse::from).toList();
    }

    @GetMapping("/{listingId}/customizations")
    List<CustomizationService.GroupView> customizations(Authentication authentication,@PathVariable UUID listingId) {
        return customizations.get(currentUser.requireUserId(authentication),listingId);
    }

    @PutMapping("/{listingId}/customizations")
    List<CustomizationService.GroupView> updateCustomizations(Authentication authentication,@PathVariable UUID listingId,
            @Valid @RequestBody CustomizationRequest request) {
        return customizations.save(currentUser.requireUserId(authentication),listingId,request.groups());
    }

    @PutMapping("/{listingId}")
    ListingResponse update(Authentication authentication, @PathVariable UUID listingId,
                           @Valid @RequestBody ListingRequest request) {
        return ListingResponse.from(listings.update(currentUser.requireUserId(authentication), listingId,
            request.title(), request.description(), request.pricePaise(), request.availableQuantity(),
            request.pickupInstructions(), request.foodCategory() == null ? "OTHER" : request.foodCategory(),
            request.foodType() == null ? Listing.FoodType.UNSPECIFIED : request.foodType(), request.cuisine(),
            request.ingredients(), request.allergenInformation(), request.pickupAvailableFrom(), request.pickupAvailableUntil()));
    }

    @PostMapping("/{listingId}/activate")
    ListingResponse activate(Authentication authentication, @PathVariable UUID listingId) {
        return ListingResponse.from(listings.setActive(currentUser.requireUserId(authentication), listingId, true));
    }

    @PostMapping("/{listingId}/deactivate")
    ListingResponse deactivate(Authentication authentication, @PathVariable UUID listingId) {
        return ListingResponse.from(listings.setActive(currentUser.requireUserId(authentication), listingId, false));
    }

    @DeleteMapping("/{listingId}")
    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    void delete(Authentication authentication, @PathVariable UUID listingId) {
        listings.deleteUnused(currentUser.requireUserId(authentication), listingId);
    }

    public record ListingRequest(
        @NotBlank @Size(max = 255) String title,
        @NotBlank @Size(max = 2000) String description,
        @Min(1) int pricePaise,
        @Min(0) int availableQuantity,
        @Size(max = 1000) String pickupInstructions,
        @Size(max = 32) String foodCategory,
        Listing.FoodType foodType,
        @Size(max = 120) String cuisine,
        @Size(max = 2000) String ingredients,
        @Size(max = 1000) String allergenInformation,
        LocalTime pickupAvailableFrom,
        LocalTime pickupAvailableUntil
    ) {}

    public record CustomizationRequest(@jakarta.validation.constraints.NotNull List<CustomizationService.GroupInput> groups) {}

    public record ListingResponse(UUID id, UUID chefId, UUID societyId, String title, String description,
                                  String chefName, String chefCuisineSpecialties, String chefFoodCategories,
                                  int pricePaise, int availableQuantity, String pickupInstructions,
                                  Listing.Status status, Instant createdAt, String foodCategory,
                                  Listing.FoodType foodType, String cuisine, String ingredients,
                                  String allergenInformation, LocalTime pickupAvailableFrom,
                                  LocalTime pickupAvailableUntil, String photoUrl) {
        public static ListingResponse from(Listing listing) {
            Instant photoTime = listing.getPhotoUpdatedAt();
            String photo = photoTime == null ? null : "/api/marketplace/listings/" + listing.getId()
                + "/photo?v=" + photoTime.toEpochMilli();
            return new ListingResponse(listing.getId(), listing.getChef().getId(), listing.getSocietyId(),
                listing.getTitle(), listing.getDescription(), listing.getChef().getDisplayName(),
                listing.getChef().getCuisineSpecialties(), listing.getChef().getFoodCategories(),
                listing.getPricePaise(), listing.getAvailableQuantity(), listing.getPickupInstructions(),
                listing.getStatus(), listing.getCreatedAt(), listing.getFoodCategory(), listing.getFoodType(),
                listing.getCuisine(), listing.getIngredients(), listing.getAllergenInformation(),
                listing.getPickupAvailableFrom(), listing.getPickupAvailableUntil(), photo);
        }
    }
}
