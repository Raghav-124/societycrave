package com.oursociety.society;

import com.oursociety.auth.AuthService;
import com.oursociety.user.User;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.AssertTrue;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.ResponseEntity;

import java.util.List;

@RestController
@RequestMapping("/api/societies")
public class SocietyController {
    private final SocietyService societyService;
    private final ManualSocietyService manualSocieties;
    private final AuthService authService;

    public SocietyController(SocietyService societyService, ManualSocietyService manualSocieties, AuthService authService) {
        this.societyService = societyService;
        this.manualSocieties = manualSocieties;
        this.authService = authService;
    }

    @GetMapping("/search")
    List<SocietyService.SocietyDiscovery> search(
        @RequestParam(defaultValue = "") String name,
        @RequestParam(defaultValue = "") String locality,
        @RequestParam(defaultValue = "") String city,
        @RequestParam(defaultValue = "") String pinCode
    ) {
        return societyService.search(name, locality, city, pinCode);
    }

    /** Adds provider diagnostics for the current UI while the original array endpoint remains available. */
    @GetMapping("/discovery/search")
    SocietyService.DiscoveryResponse searchWithStatus(
        @RequestParam(defaultValue = "") String q
    ) {
        return societyService.searchDetailed(q);
    }

    @GetMapping("/nearby")
    List<SocietyService.SocietyDiscovery> nearby(
        @RequestParam double lat,
        @RequestParam double lon,
        @RequestParam(defaultValue = "10") double radiusKm
    ) {
        return societyService.nearby(lat, lon, radiusKm);
    }

    @GetMapping("/discovery/nearby")
    SocietyService.DiscoveryResponse nearbyWithStatus(
        @RequestParam double lat,
        @RequestParam double lon,
        @RequestParam(defaultValue = "10") double radiusKm
    ) {
        return societyService.nearbyDetailed(lat, lon, radiusKm);
    }

    @GetMapping("/manual/candidates")
    List<SocietyService.SocietyDiscovery> manualCandidates(
        @RequestParam String name, @RequestParam String city,
        @RequestParam double lat, @RequestParam double lon
    ) {
        return manualSocieties.candidates(city, name, lat, lon);
    }

    @PostMapping("/manual")
    ResponseEntity<ManualRegistrationResponse> registerManual(
        @AuthenticationPrincipal OidcUser principal,
        @Valid @RequestBody ManualRegistrationRequest request
    ) {
        User user = authService.requireAuthenticatedUser(principal);
        ManualSocietyService.RegistrationOutcome result = manualSocieties.register(
            new ManualSocietyService.Submission(request.idempotencyKey(), request.name(), request.address(),
                request.locality(), request.city(), request.state(), request.pinCode(), request.latitude(),
                request.longitude(), request.residentialDeclarationAccepted(), request.confirmDistinctFromSuggestions()),
            user.getId());
        ManualRegistrationResponse body = new ManualRegistrationResponse(
            result.society() == null ? null : SocietyResponse.from(result.society()), result.candidates(), result.idempotentReplay());
        return ResponseEntity.status(result.society() == null ? HttpStatus.CONFLICT : HttpStatus.CREATED).body(body);
    }

    @PostMapping({"/import", "/register"})
    @ResponseStatus(HttpStatus.CREATED)
    SocietyResponse importExternal(
        @AuthenticationPrincipal OidcUser principal,
        @Valid @RequestBody ImportRequest request
    ) {
        if (principal == null) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return SocietyResponse.from(societyService.importExternal(new SocietyService.ImportRequest(
            request.source(), request.externalPlaceId(), request.name(), request.address(), request.locality(),
            request.city(), request.pinCode(), request.latitude(), request.longitude(), request.residentialUseConfirmed()
        )));
    }

    public record ImportRequest(
        @NotBlank @Pattern(regexp = "OPENSTREETMAP", flags = Pattern.Flag.CASE_INSENSITIVE) String source,
        @NotBlank @Size(max = 32) String externalPlaceId,
        @Size(max = 255) String name,
        @Size(max = 2048) String address,
        @Size(max = 255) String locality,
        @Size(max = 255) String city,
        @Size(max = 32) String pinCode,
        @DecimalMin("-90") @DecimalMax("90") Double latitude,
        @DecimalMin("-180") @DecimalMax("180") Double longitude,
        boolean residentialUseConfirmed
    ) {}

    public record ManualRegistrationRequest(
        @NotBlank @Size(max = 64) @Pattern(regexp = "[A-Za-z0-9_-]{16,64}") String idempotencyKey,
        @NotBlank @Size(max = 255) String name,
        @NotBlank @Size(max = 2048) String address,
        @NotBlank @Size(max = 255) String locality,
        @NotBlank @Size(max = 255) String city,
        @NotBlank @Size(max = 128) String state,
        @NotBlank @Pattern(regexp = "[1-9][0-9]{5}") String pinCode,
        @jakarta.validation.constraints.NotNull @DecimalMin("-90") @DecimalMax("90") Double latitude,
        @jakarta.validation.constraints.NotNull @DecimalMin("-180") @DecimalMax("180") Double longitude,
        @AssertTrue boolean residentialDeclarationAccepted,
        boolean confirmDistinctFromSuggestions
    ) {}

    public record ManualRegistrationResponse(SocietyResponse society,
                                             List<SocietyService.SocietyDiscovery> candidates,
                                             boolean idempotentReplay) {}

    record SocietyResponse(java.util.UUID id, String name, String address, String locality, String city,
                           String state, String pinCode, Double latitude, Double longitude, String source,
                           String externalPlaceId, boolean persisted, String verificationStatus,
                           String residentialClassification) {
        static SocietyResponse from(Society society) {
            return new SocietyResponse(society.getId(), society.getName(), society.getAddress(), society.getLocality(),
                society.getCity(), society.getState(), society.getPinCode(), society.getLatitude(), society.getLongitude(),
                society.getSource(), society.getExternalPlaceId(), true, society.getVerificationStatus(),
                society.getResidentialClassification());
        }
    }
}
