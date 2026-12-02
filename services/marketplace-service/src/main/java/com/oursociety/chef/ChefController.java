package com.oursociety.chef;

import com.oursociety.security.CurrentUserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/chefs")
public class ChefController {
    private final ChefService chefs;
    private final CurrentUserService currentUser;

    public ChefController(ChefService chefs, CurrentUserService currentUser) {
        this.chefs = chefs;
        this.currentUser = currentUser;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ChefResponse onboard(Authentication authentication, @Valid @RequestBody OnboardRequest request) {
        UUID userId = currentUser.requireUserId(authentication);
        // New profiles use Marketplace-owned, validated uploads; the legacy URL field is retained only for wire compatibility.
        return ChefResponse.from(chefs.onboard(userId, request.societyId(), request.displayName(),
            null, request.bio(), request.cuisineSpecialties(), request.foodCategories(),
            request.pickupInstructions()));
    }

    @GetMapping("/me")
    ChefResponse me(Authentication authentication) {
        return ChefResponse.from(chefs.forUser(currentUser.requireUserId(authentication)));
    }

    public record OnboardRequest(
        @NotNull UUID societyId,
        @NotBlank @Size(max = 255) String displayName,
        @Size(max = 2048) String profilePhotoUrl,
        @NotBlank @Size(max = 2000) String bio,
        @NotBlank @Size(max = 1000) String cuisineSpecialties,
        @NotBlank @Size(max = 1000) String foodCategories,
        @NotBlank @Size(max = 1000) String pickupInstructions
    ) {}

    public record ChefResponse(UUID id, UUID userId, UUID societyId, String displayName, String profilePhotoUrl,
                               String bio, String cuisineSpecialties, String foodCategories,
                               String pickupInstructions, java.time.Instant createdAt) {
        static ChefResponse from(Chef chef) {
            String photoUrl = chef.getPhotoUpdatedAt() == null ? null
                : "/api/marketplace/chefs/" + chef.getId() + "/photo?v=" + chef.getPhotoUpdatedAt().toEpochMilli();
            return new ChefResponse(chef.getId(), chef.getUserId(), chef.getSocietyId(), chef.getDisplayName(),
                photoUrl, chef.getBio(), chef.getCuisineSpecialties(), chef.getFoodCategories(),
                chef.getPickupInstructions(), chef.getCreatedAt());
        }
    }
}
