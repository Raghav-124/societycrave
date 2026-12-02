package com.oursociety.chef;

import com.oursociety.identity.IdentityClient;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Service
public class ChefService {
    private final ChefRepository chefs;
    private final IdentityClient identity;

    public ChefService(ChefRepository chefs, IdentityClient identity) {
        this.chefs = chefs;
        this.identity = identity;
    }

    @Transactional
    public Chef onboard(UUID userId, UUID societyId, String displayName, String profilePhotoUrl, String bio,
                        String cuisineSpecialties, String foodCategories, String pickupInstructions) {
        identity.requireActiveMembership(userId, societyId);
        if (chefs.findByUserId(userId).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Chef profile already exists");
        }
        try {
            return chefs.saveAndFlush(new Chef(userId, societyId, clean(displayName), cleanNullable(profilePhotoUrl),
                clean(bio), clean(cuisineSpecialties), clean(foodCategories), clean(pickupInstructions)));
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Chef profile already exists", exception);
        }
    }

    @Transactional(readOnly = true)
    public Chef forUser(UUID userId) {
        Chef chef = chefs.findByUserId(userId).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND, "Chef profile not found"));
        identity.requireActiveMembership(userId, chef.getSocietyId());
        return chef;
    }

    @Transactional(readOnly = true)
    public Chef requireOwnedActiveChef(UUID userId) {
        Chef chef = chefs.findByUserId(userId).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.FORBIDDEN, "Chef profile required"));
        identity.requireActiveMembership(userId, chef.getSocietyId());
        return chef;
    }

    private static String clean(String value) {
        return value == null ? "" : value.trim();
    }

    private static String cleanNullable(String value) {
        String cleaned = clean(value);
        return cleaned.isBlank() ? null : cleaned;
    }
}
