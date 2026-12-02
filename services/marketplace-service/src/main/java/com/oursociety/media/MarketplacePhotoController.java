package com.oursociety.media;

import com.oursociety.chef.ChefRepository;
import com.oursociety.chef.ChefService;
import com.oursociety.identity.IdentityClient;
import com.oursociety.listing.ListingService;
import com.oursociety.security.CurrentUserService;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.UUID;

/** Owns authenticated chef and listing image upload, retrieval and removal within Marketplace. */
@Validated
@RestController
public class MarketplacePhotoController {
    private final CurrentUserService currentUser;
    private final ChefService chefs;
    private final ChefRepository chefRepository;
    private final ListingService listings;
    private final IdentityClient identity;
    private final MarketplaceImageProcessor processor;
    private final MarketplacePhotoRepository photos;

    public MarketplacePhotoController(CurrentUserService currentUser, ChefService chefs, ChefRepository chefRepository,
                                      ListingService listings, IdentityClient identity,
                                      MarketplaceImageProcessor processor, MarketplacePhotoRepository photos) {
        this.currentUser = currentUser;
        this.chefs = chefs;
        this.chefRepository = chefRepository;
        this.listings = listings;
        this.identity = identity;
        this.processor = processor;
        this.photos = photos;
    }

    @PostMapping(path = "/api/chefs/me/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    PhotoResult uploadChef(Authentication authentication, @RequestPart("photo") @NotNull MultipartFile photo) {
        var chef = chefs.requireOwnedActiveChef(currentUser.requireUserId(authentication));
        var optimized = processor.process(read(photo), photo.getContentType());
        photos.saveChef(chef.getId(), optimized.bytes());
        return new PhotoResult("/api/marketplace/chefs/" + chef.getId() + "/photo", "image/jpeg");
    }

    @DeleteMapping("/api/chefs/me/photo")
    ResponseEntity<Void> removeChef(Authentication authentication) {
        var chef = chefs.requireOwnedActiveChef(currentUser.requireUserId(authentication));
        photos.deleteChef(chef.getId());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/chefs/{chefId}/photo")
    ResponseEntity<byte[]> chefPhoto(Authentication authentication, @PathVariable UUID chefId) {
        UUID userId = currentUser.requireUserId(authentication);
        var chef = chefRepository.findById(chefId).orElseThrow(() -> notFound());
        requireMembership(userId, chef.getSocietyId());
        return image(photos.chefPhoto(chefId).orElseThrow(() -> notFound()));
    }

    @PostMapping(path = "/api/listings/{listingId}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    PhotoResult uploadListing(Authentication authentication, @PathVariable UUID listingId,
                              @RequestPart("photo") @NotNull MultipartFile photo) {
        UUID userId = currentUser.requireUserId(authentication);
        var listing = listings.requireOwnedForPhoto(userId, listingId);
        var optimized = processor.process(read(photo), photo.getContentType());
        photos.saveListing(listing.getId(), optimized.bytes());
        return new PhotoResult("/api/marketplace/listings/" + listing.getId() + "/photo", "image/jpeg");
    }

    @DeleteMapping("/api/listings/{listingId}/photo")
    ResponseEntity<Void> removeListing(Authentication authentication, @PathVariable UUID listingId) {
        var listing = listings.requireOwnedForPhoto(currentUser.requireUserId(authentication), listingId);
        photos.deleteListing(listing.getId());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/listings/{listingId}/photo")
    ResponseEntity<byte[]> listingPhoto(Authentication authentication, @PathVariable UUID listingId) {
        UUID userId = currentUser.requireUserId(authentication);
        var listing = listings.requireListing(listingId);
        requireMembership(userId, listing.getSocietyId());
        return image(photos.listingPhoto(listingId).orElseThrow(() -> notFound()));
    }

    private void requireMembership(UUID userId, UUID societyId) { identity.requireActiveMembership(userId, societyId); }

    private static byte[] read(MultipartFile file) {
        if (file == null || file.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose an image first");
        if (file.getSize() > MarketplaceImageProcessor.MAX_UPLOAD_BYTES) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Images must be 2 MiB or smaller");
        }
        try { return file.getBytes(); }
        catch (IOException exception) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Image upload could not be read"); }
    }

    private static ResponseEntity<byte[]> image(MarketplacePhotoRepository.StoredPhoto stored) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.IMAGE_JPEG);
        headers.setCacheControl(CacheControl.noStore());
        headers.set("X-Content-Type-Options", "nosniff");
        headers.setContentLength(stored.bytes().length);
        return new ResponseEntity<>(stored.bytes(), headers, HttpStatus.OK);
    }

    private static ResponseStatusException notFound() { return new ResponseStatusException(HttpStatus.NOT_FOUND, "Photo or Marketplace record not found"); }

    public record PhotoResult(String photoUrl, String contentType) {}
}
