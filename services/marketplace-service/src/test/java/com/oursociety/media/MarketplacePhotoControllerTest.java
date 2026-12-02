package com.oursociety.media;

import com.oursociety.chef.ChefRepository;
import com.oursociety.chef.ChefService;
import com.oursociety.identity.IdentityClient;
import com.oursociety.listing.Listing;
import com.oursociety.listing.ListingService;
import com.oursociety.security.CurrentUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MarketplacePhotoControllerTest {
    @Mock CurrentUserService currentUser;
    @Mock ChefService chefs;
    @Mock ChefRepository chefRepository;
    @Mock ListingService listings;
    @Mock IdentityClient identity;
    @Mock MarketplacePhotoRepository photos;
    @Mock Authentication authentication;

    private MarketplacePhotoController controller;
    private final MarketplaceImageProcessor processor = new MarketplaceImageProcessor();

    @BeforeEach
    void setUp() {
        controller = new MarketplacePhotoController(currentUser, chefs, chefRepository, listings, identity, processor, photos);
    }

    @Test
    void listingUploadStoresOnlyAfterOwnerScopedListingLookup() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID listingId = UUID.randomUUID();
        Listing listing = mock(Listing.class);
        when(currentUser.requireUserId(authentication)).thenReturn(userId);
        when(listings.requireOwnedForPhoto(userId, listingId)).thenReturn(listing);
        when(listing.getId()).thenReturn(listingId);

        MarketplacePhotoController.PhotoResult result = controller.uploadListing(
            authentication, listingId, png("meal.png"));

        assertEquals("/api/marketplace/listings/" + listingId + "/photo", result.photoUrl());
        verify(listings).requireOwnedForPhoto(userId, listingId);
        verify(photos).saveListing(eq(listingId), any(byte[].class));
    }

    @Test
    void listingUploadDoesNotStoreWhenOwnershipCheckRejectsCaller() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID listingId = UUID.randomUUID();
        when(currentUser.requireUserId(authentication)).thenReturn(userId);
        when(listings.requireOwnedForPhoto(userId, listingId)).thenThrow(
            new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing not found"));

        assertThrows(ResponseStatusException.class, () -> controller.uploadListing(authentication, listingId, png("meal.png")));
        verifyNoInteractions(photos);
    }

    @Test
    void societyPhotoIsNotReadUntilIdentityConfirmsMembership() {
        UUID userId = UUID.randomUUID();
        UUID chefId = UUID.randomUUID();
        UUID societyId = UUID.randomUUID();
        var chef = new com.oursociety.chef.Chef(userId, societyId, "Neighbour kitchen", null,
            "Home food", "Indian", "Meals", "Lobby");
        when(currentUser.requireUserId(authentication)).thenReturn(userId);
        when(chefRepository.findById(chefId)).thenReturn(Optional.of(chef));
        doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "Active membership required"))
            .when(identity).requireActiveMembership(userId, societyId);

        assertThrows(ResponseStatusException.class, () -> controller.chefPhoto(authentication, chefId));
        verifyNoInteractions(photos);
    }

    private static MockMultipartFile png(String name) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(12, 8, BufferedImage.TYPE_INT_ARGB), "png", bytes);
        return new MockMultipartFile("photo", name, "image/png", bytes.toByteArray());
    }
}
