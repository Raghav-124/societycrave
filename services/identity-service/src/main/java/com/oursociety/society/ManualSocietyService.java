package com.oursociety.society;

import jakarta.persistence.EntityManager;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.text.Normalizer;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Stores resident-submitted societies separately from provider-classified OSM places. */
@Service
public class ManualSocietyService {
    private static final String SOURCE = "MANUAL";
    private static final int MAX_CANDIDATES = 100;
    private static final double DUPLICATE_RADIUS_KM = 2.0;
    private static final int MAX_SUBMISSIONS_PER_HOUR = 5;
    private static final double EARTH_RADIUS_KM = 6371.0088;

    private final SocietyRepository societies;
    private final EntityManager entityManager;

    public ManualSocietyService(SocietyRepository societies, EntityManager entityManager) {
        this.societies = societies;
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public List<SocietyService.SocietyDiscovery> candidates(String city, String name, double latitude, double longitude) {
        validateCoordinates(latitude, longitude);
        String normalizedCity = clean(city, 128, "City");
        String normalizedName = normalizeName(name);
        return societies.findByCityIgnoreCase(normalizedCity,
                PageRequest.of(0, MAX_CANDIDATES, Sort.by("name").ascending().and(Sort.by("id").ascending())))
            .stream()
            .filter(society -> !"ADMIN_REJECTED".equals(society.getVerificationStatus()))
            .filter(society -> society.getLatitude() != null && society.getLongitude() != null)
            .map(society -> new Candidate(society, distance(latitude, longitude,
                society.getLatitude(), society.getLongitude()), similarity(normalizedName, normalizeName(society.getName()))))
            .filter(candidate -> candidate.distanceKm() <= DUPLICATE_RADIUS_KM && candidate.similarity() >= 0.45)
            .sorted(Comparator.comparingDouble(Candidate::distanceKm)
                .thenComparing(candidate -> candidate.society().getName(), String.CASE_INSENSITIVE_ORDER))
            .limit(10)
            .map(candidate -> discovery(candidate.society(), candidate.distanceKm()))
            .toList();
    }

    @Transactional
    public RegistrationOutcome register(Submission request, UUID userId) {
        validateCoordinates(request.latitude(), request.longitude());
        String key = clean(request.idempotencyKey(), 64, "Submission key");
        if (!key.matches("[A-Za-z0-9_-]{16,64}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid submission key");
        }
        if (!request.residentialDeclarationAccepted()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Residential declaration is required");
        }
        String name = clean(request.name(), 255, "Society name");
        String address = clean(request.address(), 2048, "Address");
        String locality = clean(request.locality(), 255, "Locality");
        String city = clean(request.city(), 255, "City");
        String state = clean(request.state(), 128, "State");
        String pinCode = clean(request.pinCode(), 32, "PIN code");
        if (!pinCode.matches("[1-9][0-9]{5}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid six-digit Indian PIN code");
        }

        lock("MANUAL_IDEMPOTENCY", key);
        Society previous = societies.findByManualSubmissionKey(key).orElse(null);
        if (previous != null) {
            if (!userId.equals(previous.getCreatedByUserId())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Submission key has already been used");
            }
            return new RegistrationOutcome(previous, List.of(), true);
        }

        // Serialize matching name/city checks so simultaneous retries cannot create duplicate rows.
        String duplicateKey = normalizeName(name) + "|" + normalizeName(city);
        lock("MANUAL_DUPLICATE", duplicateKey);
        if (societies.countByCreatedByUserIdAndCreatedAtAfter(userId, Instant.now().minus(1, ChronoUnit.HOURS))
            >= MAX_SUBMISSIONS_PER_HOUR) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                "You have reached the society submission limit. Try again later.");
        }

        List<SocietyService.SocietyDiscovery> candidates = candidates(city, name, request.latitude(), request.longitude());
        if (!candidates.isEmpty() && !request.confirmDistinctFromSuggestions()) {
            return new RegistrationOutcome(null, candidates, false);
        }

        Society saved = societies.saveAndFlush(new Society(name, address, locality, city, pinCode,
            request.latitude(), request.longitude(), SOURCE, null, "MANUAL_SUBMITTED", key, userId,
            state, null));
        return new RegistrationOutcome(saved, List.of(), false);
    }

    @Transactional
    public Society moderate(UUID societyId, boolean approved) {
        Society society = societies.findById(societyId).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND, "Society not found"));
        if (!SOURCE.equals(society.getSource())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only manually submitted societies can be moderated");
        }
        society.setVerificationStatus(approved ? "ADMIN_APPROVED" : "ADMIN_REJECTED");
        return society;
    }

    private void lock(String namespace, String key) {
        entityManager.createNativeQuery("select pg_advisory_xact_lock(hashtext(:namespace), hashtext(:key))")
            .setParameter("namespace", namespace)
            .setParameter("key", key)
            .getSingleResult();
    }

    private static SocietyService.SocietyDiscovery discovery(Society society, double distanceKm) {
        return new SocietyService.SocietyDiscovery(society.getId(), society.getName(), society.getAddress(),
            society.getLocality(), society.getCity(), society.getPinCode(), society.getLatitude(),
            society.getLongitude(), distanceKm, society.getSource(), society.getExternalPlaceId(), true,
            society.getVerificationStatus(), society.getResidentialClassification());
    }

    private static String clean(String value, int max, String label) {
        if (value == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, label + " is required");
        String normalized = Normalizer.normalize(value, Normalizer.Form.NFKC).trim().replaceAll("\\s+", " ");
        if (normalized.isBlank() || normalized.length() > max || normalized.codePoints().anyMatch(Character::isISOControl)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid " + label.toLowerCase(Locale.ROOT));
        }
        return normalized;
    }

    private static String normalizeName(String value) {
        return Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFKC)
            .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim().replaceAll("\\s+", " ");
    }

    private static double similarity(String left, String right) {
        if (left.isBlank() || right.isBlank()) return 0;
        if (left.equals(right)) return 1;
        java.util.Set<String> first = new java.util.HashSet<>(List.of(left.split(" ")));
        java.util.Set<String> second = new java.util.HashSet<>(List.of(right.split(" ")));
        long intersection = first.stream().filter(second::contains).count();
        return (double) intersection / (first.size() + second.size() - intersection);
    }

    private static void validateCoordinates(double latitude, double longitude) {
        if (!Double.isFinite(latitude) || !Double.isFinite(longitude)
            || latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid society map coordinates");
        }
    }

    private static double distance(double latitude1, double longitude1, double latitude2, double longitude2) {
        double lat = Math.toRadians(latitude2 - latitude1);
        double lon = Math.toRadians(longitude2 - longitude1);
        double value = Math.pow(Math.sin(lat / 2), 2)
            + Math.cos(Math.toRadians(latitude1)) * Math.cos(Math.toRadians(latitude2)) * Math.pow(Math.sin(lon / 2), 2);
        return EARTH_RADIUS_KM * 2 * Math.atan2(Math.sqrt(value), Math.sqrt(1 - value));
    }

    public record Submission(String idempotencyKey, String name, String address, String locality, String city,
                             String state, String pinCode, double latitude, double longitude,
                             boolean residentialDeclarationAccepted, boolean confirmDistinctFromSuggestions) {}
    public record RegistrationOutcome(Society society, List<SocietyService.SocietyDiscovery> candidates,
                                     boolean idempotentReplay) {}
    private record Candidate(Society society, double distanceKm, double similarity) {}
}
