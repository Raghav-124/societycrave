package com.oursociety.user;

import com.oursociety.auth.AuthService;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

/** Applies self-only avatar preferences and photo operations for the authenticated OIDC account. */
@Service
public class ProfilePhotoService {
    private final AuthService auth;
    private final UserRepository users;
    private final ProfilePhotoRepository photos;
    private final ProfilePhotoImageProcessor processor;

    public ProfilePhotoService(AuthService auth, UserRepository users, ProfilePhotoRepository photos, ProfilePhotoImageProcessor processor) {
        this.auth = auth; this.users = users; this.photos = photos; this.processor = processor;
    }

    @Transactional
    public ProfileView view(OidcUser principal, String googlePhotoUrl) {
        User user = auth.requireAuthenticatedUser(principal);
        var photoUpdatedAt = photos.updatedAt(user.getId());
        boolean hasCustomPhoto = photoUpdatedAt.isPresent();
        boolean initialsOnly = user.getAvatarPreference() == User.AvatarPreference.INITIALS;
        String custom = photoUpdatedAt.map(updated -> "/api/auth/profile-photo?v=" + updated.toEpochMilli()).orElse(null);
        String effective = initialsOnly ? null : hasCustomPhoto ? custom : googlePhotoUrl;
        return new ProfileView(user, effective, custom, googlePhotoUrl, hasCustomPhoto);
    }

    @Transactional
    public ProfileView upload(OidcUser principal, byte[] contents, String contentType) {
        User user = auth.requireAuthenticatedUser(principal);
        ProfilePhotoImageProcessor.ProcessedPhoto photo = processor.process(contents, contentType);
        photos.save(user.getId(), photo.bytes());
        return view(principal, principal.getClaimAsString("picture"));
    }

    @Transactional
    public ProfileView removeCustomPhoto(OidcUser principal) {
        User user = auth.requireAuthenticatedUser(principal);
        photos.delete(user.getId());
        user.setAvatarPreference(User.AvatarPreference.INITIALS);
        return view(principal, principal.getClaimAsString("picture"));
    }

    @Transactional
    public ProfileView restoreGooglePhoto(OidcUser principal) {
        User user = auth.requireAuthenticatedUser(principal);
        photos.delete(user.getId());
        user.setAvatarPreference(User.AvatarPreference.AUTO);
        return view(principal, principal.getClaimAsString("picture"));
    }

    @Transactional
    public ProfileView preference(OidcUser principal, User.AvatarPreference preference) {
        if (preference == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Avatar preference is required");
        User user = auth.requireAuthenticatedUser(principal);
        user.setAvatarPreference(preference);
        return view(principal, principal.getClaimAsString("picture"));
    }

    @Transactional(readOnly = true)
    public PrivatePhoto photo(OidcUser principal) {
        UUID userId = auth.requireAuthenticatedUser(principal).getId();
        ProfilePhotoRepository.StoredPhoto photo = photos.find(userId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No custom profile photo is stored"));
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.IMAGE_JPEG);
        headers.setCacheControl(CacheControl.noStore().getHeaderValue());
        headers.set("X-Content-Type-Options", "nosniff");
        headers.set("Content-Disposition", "inline; filename=\"profile.jpg\"");
        return new PrivatePhoto(photo.bytes(), headers);
    }

    public record ProfileView(User user, String profilePhotoUrl, String customProfilePhotoUrl,
                              String googleProfilePhotoUrl, boolean hasCustomProfilePhoto) {}
    public record PrivatePhoto(byte[] bytes, HttpHeaders headers) {}
}
