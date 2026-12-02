package com.oursociety.society;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/** Combines bounded local queries with provider results while Identity remains the only persistence owner. */
@Service
public class SocietyService {
    static final String OPENSTREETMAP = "OPENSTREETMAP";
    private static final double EARTH_RADIUS_KM = 6371.0088;
    private static final int RESULT_LIMIT = 50;
    private static final List<Double> RADIUS_OPTIONS_KM = List.of(5.0, 10.0, 25.0, 50.0);
    private static final Pattern OSM_ID = Pattern.compile("^(NODE|WAY|RELATION):[1-9][0-9]{0,18}$");

    private final SocietyRepository societies;
    private final NominatimClient nominatim;
    private final OverpassClient overpass;
    private final SocietyDiscoveryCache discoveryCache;
    private final SocietyRegistrationService registration;

    public SocietyService(
        SocietyRepository societies,
        NominatimClient nominatim,
        OverpassClient overpass,
        SocietyDiscoveryCache discoveryCache,
        SocietyRegistrationService registration
    ) {
        this.societies = societies;
        this.nominatim = nominatim;
        this.overpass = overpass;
        this.discoveryCache = discoveryCache;
        this.registration = registration;
    }

    /** Keeps the legacy list contract for existing consumers; new clients can also read provider status. */
    public List<SocietyDiscovery> search(String name, String locality, String city, String pinCode) {
        return searchDetailed(name, locality, city, pinCode).societies();
    }

    public DiscoveryResponse searchDetailed(String name, String locality, String city, String pinCode) {
        String normalizedName = normalize(name);
        String normalizedLocality = normalize(locality);
        String normalizedCity = normalize(city);
        String normalizedPinCode = normalize(pinCode);
        List<Society> local = societies.search(
            normalizedName,
            normalizedLocality,
            normalizedCity,
            normalizedPinCode,
            PageRequest.of(0, RESULT_LIMIT, Sort.by("name").ascending().and(Sort.by("id").ascending()))
        ).getContent();

        String query = List.of(normalizedName, normalizedLocality, normalizedCity, normalizedPinCode).stream()
            .filter(value -> !value.isBlank())
            .collect(java.util.stream.Collectors.joining(", "));
        ExternalDiscoveryResult external = query.isBlank()
            ? ExternalDiscoveryResult.of(List.of(), DiscoveryProviderStatus.EMPTY)
            : nominatim.search(query);
        List<SocietyDiscovery> merged = merge(local.stream().map(this::fromStored).toList(), external.societies(), null);
        return new DiscoveryResponse(merged.stream().limit(RESULT_LIMIT).toList(), external.status(), "", "");
    }

    public DiscoveryResponse searchDetailed(String query) {
        String normalized = normalize(query).replaceAll("\\s+", " ");
        String pattern = normalized.isBlank() ? "%%" : "%" + normalized.toLowerCase(Locale.ROOT) + "%";
        List<Society> local = societies.searchText(pattern,
            PageRequest.of(0, RESULT_LIMIT, Sort.by("name").ascending().and(Sort.by("id").ascending())))
            .getContent();
        ExternalDiscoveryResult external = normalized.isBlank()
            ? ExternalDiscoveryResult.of(List.of(), DiscoveryProviderStatus.EMPTY)
            : nominatim.search(normalized);
        List<SocietyDiscovery> merged = merge(local.stream().map(this::fromStored).toList(), external.societies(), null);
        return new DiscoveryResponse(merged.stream().limit(RESULT_LIMIT).toList(), external.status(), "", "");
    }

    /** Uses an indexed geographic envelope, a database Haversine predicate and a final exact Java check. */
    public List<SocietyDiscovery> nearby(double latitude, double longitude, double radiusKm) {
        return nearbyDetailed(latitude, longitude, radiusKm).societies();
    }

    public DiscoveryResponse nearbyDetailed(double latitude, double longitude, double radiusKm) {
        validateCoordinates(latitude, longitude);
        if (!Double.isFinite(radiusKm) || !RADIUS_OPTIONS_KM.contains(radiusKm)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Radius must be 5, 10, 25, or 50 km");
        }
        GeoBounds bounds = GeoBounds.around(latitude, longitude, radiusKm);
        List<Society> local = societies.findNearbyCandidates(
            latitude, longitude, radiusKm,
            bounds.south(), bounds.north(), bounds.west(), bounds.east(),
            bounds.crossesAntimeridian(), bounds.allLongitudes(),
            PageRequest.of(0, RESULT_LIMIT)
        );
        List<SocietyDiscovery> localResults = local.stream()
            .map(society -> fromStored(society, distance(latitude, longitude, society.getLatitude(), society.getLongitude())))
            .filter(result -> result.distanceKm() != null && result.distanceKm() <= radiusKm)
            .toList();

        ExternalDiscoveryResult external = overpass.nearby(latitude, longitude, radiusKm);
        String locality = external.locality();
        String city = external.city();
        if (locality.isBlank() || city.isBlank()) {
            LocationContext reverse = nominatim.reverseGeocode(latitude, longitude);
            if (reverse != null) {
                if (locality.isBlank()) locality = reverse.locality();
                if (city.isBlank()) city = reverse.city();
            }
        }
        List<SocietyDiscovery> merged = merge(localResults, external.societies(), new Origin(latitude, longitude)).stream()
            .filter(result -> result.distanceKm() != null && result.distanceKm() <= radiusKm)
            .sorted(Comparator.comparingDouble(SocietyDiscovery::distanceKm)
                .thenComparing(SocietyDiscovery::name, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(SocietyDiscovery::identityKey))
            .limit(RESULT_LIMIT)
            .toList();
        return new DiscoveryResponse(merged, external.status(), locality, city);
    }

    /**
     * Resolves the OSM identity on the server. Client-supplied names and coordinates are only display hints
     * and never become persisted values.
     */
    public Society importExternal(ImportRequest request) {
        if (request == null || !OPENSTREETMAP.equalsIgnoreCase(normalize(request.source()))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only OpenStreetMap places can be registered");
        }
        String externalPlaceId = normalize(request.externalPlaceId()).toUpperCase(Locale.ROOT);
        if (!OSM_ID.matcher(externalPlaceId).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid OpenStreetMap place identifier");
        }

        // An already saved Identity-owned record does not need a provider request or client data.
        Society existing = societies.findBySourceAndExternalPlaceId(OPENSTREETMAP, externalPlaceId).orElse(null);
        if (existing != null) return existing;

        ExternalSociety canonical = discoveryCache.place(externalPlaceId).orElse(null);
        if (canonical == null) {
            ExternalDiscoveryResult verified = nominatim.lookup(externalPlaceId);
            if (verified.status() == DiscoveryProviderStatus.TIMEOUT
                || verified.status() == DiscoveryProviderStatus.HTTP_REJECTED
                || verified.status() == DiscoveryProviderStatus.INVALID_RESPONSE
                || verified.status() == DiscoveryProviderStatus.CONNECTIVITY_FAILURE
                || verified.status() == DiscoveryProviderStatus.THROTTLED
                || verified.status() == DiscoveryProviderStatus.DISABLED) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "The selected place could not be verified right now");
            }
            canonical = verified.societies().stream().findFirst().orElse(null);
        }
        if (canonical == null || !externalPlaceId.equals(canonical.externalPlaceId())) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                "The selected OpenStreetMap place is not a verified residential result");
        }
        if (canonical.classification() == ResidentialClassification.AMBIGUOUS_APARTMENT
            && !request.residentialUseConfirmed()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                "Confirm that this apartment is a residential society before continuing");
        }
        return registration.register(canonical);
    }

    private List<SocietyDiscovery> merge(
        List<SocietyDiscovery> local,
        List<ExternalSociety> external,
        Origin origin
    ) {
        Map<String, Society> persistedByExternalId = Map.of();
        List<String> identifiers = external.stream().map(ExternalSociety::externalPlaceId).distinct().toList();
        if (!identifiers.isEmpty()) {
            persistedByExternalId = societies.findAllBySourceAndExternalPlaceIdIn(OPENSTREETMAP, identifiers).stream()
                .collect(java.util.stream.Collectors.toMap(
                    Society::getExternalPlaceId, society -> society, (left, right) -> left));
        }

        LinkedHashMap<String, SocietyDiscovery> merged = new LinkedHashMap<>();
        local.forEach(item -> merged.put(item.identityKey(), item));
        for (ExternalSociety place : external) {
            Society stored = persistedByExternalId.get(place.externalPlaceId());
            Double distanceKm = origin == null ? null : stored != null
                && stored.getLatitude() != null && stored.getLongitude() != null
                ? distance(origin.latitude(), origin.longitude(), stored.getLatitude(), stored.getLongitude())
                : distance(origin.latitude(), origin.longitude(), place.latitude(), place.longitude());
            SocietyDiscovery candidate = stored == null
                ? fromExternal(place, distanceKm)
                : fromStored(stored, distanceKm);
            merged.merge(candidate.identityKey(), candidate, (oldValue, newValue) ->
                oldValue.distanceKm() == null && newValue.distanceKm() != null ? newValue : oldValue);
        }
        return new ArrayList<>(merged.values());
    }

    private SocietyDiscovery fromStored(Society society) {
        return fromStored(society, null);
    }

    private SocietyDiscovery fromStored(Society society, Double distanceKm) {
        return new SocietyDiscovery(
            society.getId(), society.getName(), society.getAddress(), society.getLocality(), society.getCity(),
            society.getPinCode(), society.getLatitude(), society.getLongitude(), distanceKm,
            society.getSource(), society.getExternalPlaceId(), true,
            society.getVerificationStatus(), society.getResidentialClassification()
        );
    }

    private SocietyDiscovery fromExternal(ExternalSociety place, Double distanceKm) {
        return new SocietyDiscovery(
            null, place.name(), place.address(), place.locality(), place.city(), place.pinCode(),
            place.latitude(), place.longitude(), distanceKm, OPENSTREETMAP, place.externalPlaceId(), false,
            null, place.classification().name()
        );
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim();
    }

    private static void validateCoordinates(double latitude, double longitude) {
        if (!Double.isFinite(latitude) || !Double.isFinite(longitude)
            || latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid coordinates");
        }
    }

    private static double distance(double latitude1, double longitude1, double latitude2, double longitude2) {
        double latitudeDelta = Math.toRadians(latitude2 - latitude1);
        double longitudeDelta = Math.toRadians(longitude2 - longitude1);
        double a = Math.sin(latitudeDelta / 2) * Math.sin(latitudeDelta / 2)
            + Math.cos(Math.toRadians(latitude1)) * Math.cos(Math.toRadians(latitude2))
            * Math.sin(longitudeDelta / 2) * Math.sin(longitudeDelta / 2);
        return EARTH_RADIUS_KM * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    private record Origin(double latitude, double longitude) {}

    private record GeoBounds(
        double south, double north, double west, double east, boolean crossesAntimeridian, boolean allLongitudes
    ) {
        static GeoBounds around(double latitude, double longitude, double radiusKm) {
            double angular = radiusKm / EARTH_RADIUS_KM;
            double latitudeDelta = Math.toDegrees(angular);
            double south = Math.max(-90, latitude - latitudeDelta);
            double north = Math.min(90, latitude + latitudeDelta);
            if (south <= -90 || north >= 90) return new GeoBounds(south, north, -180, 180, false, true);

            double ratio = Math.sin(angular) / Math.cos(Math.toRadians(latitude));
            if (!Double.isFinite(ratio) || Math.abs(ratio) >= 1) {
                return new GeoBounds(south, north, -180, 180, false, true);
            }
            double longitudeDelta = Math.toDegrees(Math.asin(Math.abs(ratio)));
            double westUnwrapped = longitude - longitudeDelta;
            double eastUnwrapped = longitude + longitudeDelta;
            if (westUnwrapped < -180) {
                return new GeoBounds(south, north, westUnwrapped + 360, eastUnwrapped, true, false);
            }
            if (eastUnwrapped > 180) {
                return new GeoBounds(south, north, westUnwrapped, eastUnwrapped - 360, true, false);
            }
            return new GeoBounds(south, north, westUnwrapped, eastUnwrapped, false, false);
        }
    }

    public record ImportRequest(String source, String externalPlaceId, String name, String address,
                                String locality, String city, String pinCode, Double latitude, Double longitude,
                                boolean residentialUseConfirmed) {
        public ImportRequest(String source,String externalPlaceId,String name,String address,String locality,
                String city,String pinCode,Double latitude,Double longitude){
            this(source,externalPlaceId,name,address,locality,city,pinCode,latitude,longitude,false);
        }
    }

    public record DiscoveryResponse(
        List<SocietyDiscovery> societies,
        DiscoveryProviderStatus providerStatus,
        String locality,
        String city
    ) {}

    public record SocietyDiscovery(UUID id, String name, String address, String locality, String city,
                                   String pinCode, Double latitude, Double longitude, Double distanceKm,
                                   String source, String externalPlaceId, boolean persisted,
                                   String verificationStatus, String residentialClassification) {
        public String identityKey() {
            return id != null ? "DB:" + id : source + ":" + externalPlaceId;
        }
    }
}
