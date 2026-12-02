package com.oursociety.auth;

import com.oursociety.membership.MembershipService;
import com.oursociety.user.ProfilePhotoService;
import com.oursociety.user.User;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController @RequestMapping("/api/auth")
public class AuthController {
    private final AuthService authService;
    private final MembershipService membershipService;
    private final AccessTokenService accessTokenService;
    private final ProfilePhotoService profilePhotos;
    public AuthController(AuthService authService, MembershipService membershipService, AccessTokenService accessTokenService, ProfilePhotoService profilePhotos){this.authService=authService;this.membershipService=membershipService;this.accessTokenService=accessTokenService;this.profilePhotos=profilePhotos;}
    @GetMapping("/me") ResponseEntity<?> me(@AuthenticationPrincipal OidcUser principal, HttpServletResponse response, CsrfToken csrfToken) {
        if (principal == null) return ResponseEntity.status(401).build();
        csrfToken.getToken();
        var user = authService.findOrCreateAuthenticatedUser(principal);
        accessTokenService.writeCookie(response, user);
        boolean activeMembership = membershipService.membershipsFor(principal).stream()
            .anyMatch(membership -> membership.getStatus() == com.oursociety.membership.SocietyMembership.Status.ACTIVE);
        var profile = profilePhotos.view(principal, principal.getClaimAsString("picture"));
        return ResponseEntity.ok(new MeResponse(user.getId(), user.getEmail(), user.getDisplayName(), "RESIDENT",
            profile.profilePhotoUrl(), profile.customProfilePhotoUrl(), profile.googleProfilePhotoUrl(),
            user.getAvatarPreference().name(), profile.hasCustomProfilePhoto(),
            activeMembership ? "ACTIVE_MEMBERSHIP" : "ONBOARDING_REQUIRED"));
    }

    @PostMapping(path = "/profile-photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<MeResponse> uploadProfilePhoto(@AuthenticationPrincipal OidcUser principal,
                                                  @RequestParam("photo") MultipartFile photo) throws IOException {
        return profileResponse(principal, profilePhotos.upload(principal, photo.getBytes(), photo.getContentType()));
    }

    @DeleteMapping("/profile-photo")
    ResponseEntity<MeResponse> removeProfilePhoto(@AuthenticationPrincipal OidcUser principal) {
        return profileResponse(principal, profilePhotos.removeCustomPhoto(principal));
    }

    @PostMapping("/profile-photo/restore-google")
    ResponseEntity<MeResponse> restoreGooglePhoto(@AuthenticationPrincipal OidcUser principal) {
        return profileResponse(principal, profilePhotos.restoreGooglePhoto(principal));
    }

    @PutMapping("/profile-photo/preference")
    ResponseEntity<MeResponse> setAvatarPreference(@AuthenticationPrincipal OidcUser principal,
                                                   @RequestBody AvatarPreferenceRequest request) {
        User.AvatarPreference preference;
        try {
            preference = User.AvatarPreference.valueOf(request.preference());
        } catch (RuntimeException exception) {
            throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.BAD_REQUEST, "Preference must be AUTO or INITIALS");
        }
        return profileResponse(principal, profilePhotos.preference(principal, preference));
    }

    @GetMapping("/profile-photo")
    ResponseEntity<byte[]> profilePhoto(@AuthenticationPrincipal OidcUser principal) {
        ProfilePhotoService.PrivatePhoto photo = profilePhotos.photo(principal);
        return ResponseEntity.ok().headers(photo.headers()).body(photo.bytes());
    }

    private ResponseEntity<MeResponse> profileResponse(OidcUser principal, ProfilePhotoService.ProfileView profile) {
        User user = profile.user();
        boolean activeMembership = membershipService.membershipsFor(principal).stream()
            .anyMatch(membership -> membership.getStatus() == com.oursociety.membership.SocietyMembership.Status.ACTIVE);
        return ResponseEntity.ok(new MeResponse(user.getId(), user.getEmail(), user.getDisplayName(), "RESIDENT",
            profile.profilePhotoUrl(), profile.customProfilePhotoUrl(), profile.googleProfilePhotoUrl(),
            user.getAvatarPreference().name(), profile.hasCustomProfilePhoto(),
            activeMembership ? "ACTIVE_MEMBERSHIP" : "ONBOARDING_REQUIRED"));
    }

    @GetMapping("/csrf")
    CsrfToken csrf(CsrfToken token) { return token; }
    /*
     * Server sessions do not expose refresh tokens. Session continuity is
     * managed by the HttpOnly session cookie, so no refresh endpoint is needed.
     */
    record MeResponse(java.util.UUID id, String email, String displayName, String role, String profilePhotoUrl,
                      String customProfilePhotoUrl, String googleProfilePhotoUrl, String avatarPreference,
                      boolean hasCustomProfilePhoto, String onboardingStatus) {}
    record AvatarPreferenceRequest(String preference) {}
}
