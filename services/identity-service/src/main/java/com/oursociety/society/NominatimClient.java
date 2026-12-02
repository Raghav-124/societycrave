package com.oursociety.society;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Handles deliberate text searches and canonical lookups; Nominatim is never polled as autocomplete. */
@Component
public class NominatimClient {
    private static final Logger log = LoggerFactory.getLogger(NominatimClient.class);
    private final RestClient client;
    private final boolean enabled;
    private final OpenStreetMapRequestGate requestGate;
    private final SocietyDiscoveryCache cache;

    public NominatimClient(
        RestClient.Builder builder,
        @Value("${app.openstreetmap.base-url:https://nominatim.openstreetmap.org}") String baseUrl,
        @Value("${app.openstreetmap.user-agent:SocietyCrave/1.0 (local development)}") String userAgent,
        @Value("${app.openstreetmap.enabled:true}") boolean enabled,
        OpenStreetMapRequestGate requestGate,
        SocietyDiscoveryCache cache
    ) {
        this.enabled = enabled;
        this.requestGate = requestGate;
        this.cache = cache;
        this.client = builder.baseUrl(baseUrl)
            .defaultHeader(HttpHeaders.USER_AGENT, userAgent)
            .build();
    }

    /** One end-user search is cached; the UI must call this only after explicit submission. */
    public synchronized ExternalDiscoveryResult search(String query) {
        if (!enabled) return ExternalDiscoveryResult.of(List.of(), DiscoveryProviderStatus.DISABLED);
        if (query == null || query.isBlank()) return ExternalDiscoveryResult.of(List.of(), DiscoveryProviderStatus.EMPTY);
        String normalized = query.trim().replaceAll("\\s+", " ");
        String cacheKey = "nominatim:search:" + normalized.toLowerCase(Locale.ROOT);
        var cached = cache.search(cacheKey);
        if (cached.isPresent()) return cached.get();
        if (!requestGate.tryAcquire()) return ExternalDiscoveryResult.of(List.of(), DiscoveryProviderStatus.THROTTLED);

        try {
            List<NominatimPlace> places = client.get().uri(uriBuilder -> uriBuilder
                .path("/search")
                .queryParam("format", "jsonv2")
                .queryParam("addressdetails", 1)
                .queryParam("namedetails", 1)
                .queryParam("extratags", 1)
                .queryParam("limit", 20)
                .queryParam("q", normalized)
                .build())
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
            if (places == null) return invalidResponse();
            List<ExternalSociety> societies = toResidentialSocieties(places);
            ExternalDiscoveryResult result = ExternalDiscoveryResult.of(societies,
                places.size() >= 20 ? DiscoveryProviderStatus.PARTIAL
                    : societies.isEmpty() ? DiscoveryProviderStatus.EMPTY : DiscoveryProviderStatus.SUCCESS);
            cache.cacheSearch(cacheKey, result);
            return result;
        } catch (RestClientException exception) {
            return failed(exception, "search");
        }
    }

    /** Uses one locale-independent Nominatim viewbox value; nearby discovery itself uses bounded Overpass. */
    public synchronized ExternalDiscoveryResult searchNearby(double latitude, double longitude, double radiusKm) {
        if (!enabled) return ExternalDiscoveryResult.of(List.of(), DiscoveryProviderStatus.DISABLED);
        double latitudeDelta = radiusKm / 111.0;
        double longitudeDelta = radiusKm / (111.0 * Math.max(0.1, Math.cos(Math.toRadians(latitude))));
        double west = Math.max(-180, longitude - longitudeDelta);
        double east = Math.min(180, longitude + longitudeDelta);
        double north = Math.min(90, latitude + latitudeDelta);
        double south = Math.max(-90, latitude - latitudeDelta);
        String viewbox = formatViewbox(west, north, east, south);
        String query = "residential";
        String cacheKey = String.format(Locale.ROOT, "nominatim:nearby:%.3f:%.3f:%.1f", latitude, longitude, radiusKm);
        var cached = cache.search(cacheKey);
        if (cached.isPresent()) return cached.get();
        if (!requestGate.tryAcquire()) return ExternalDiscoveryResult.of(List.of(), DiscoveryProviderStatus.THROTTLED);
        try {
            List<NominatimPlace> places = client.get().uri(uriBuilder -> uriBuilder
                .path("/search")
                .queryParam("format", "jsonv2")
                .queryParam("addressdetails", 1)
                .queryParam("namedetails", 1)
                .queryParam("extratags", 1)
                .queryParam("limit", 20)
                .queryParam("q", query)
                .queryParam("viewbox", viewbox)
                .queryParam("bounded", 1)
                .build())
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
            if (places == null) return invalidResponse();
            List<ExternalSociety> societies = toResidentialSocieties(places);
            ExternalDiscoveryResult result = ExternalDiscoveryResult.of(societies,
                places.size() >= 20 ? DiscoveryProviderStatus.PARTIAL
                    : societies.isEmpty() ? DiscoveryProviderStatus.EMPTY : DiscoveryProviderStatus.SUCCESS);
            cache.cacheSearch(cacheKey, result);
            return result;
        } catch (RestClientException exception) {
            return failed(exception, "nearby search");
        }
    }

    /** Re-fetches uncached client selections and returns only canonical residential OSM data. */
    public synchronized ExternalDiscoveryResult lookup(String externalPlaceId) {
        if (!enabled) return ExternalDiscoveryResult.of(List.of(), DiscoveryProviderStatus.DISABLED);
        var cached = cache.place(externalPlaceId);
        if (cached.isPresent()) return ExternalDiscoveryResult.of(List.of(cached.get()), DiscoveryProviderStatus.SUCCESS);
        String lookupId = lookupIdentifier(externalPlaceId);
        if (lookupId == null) return ExternalDiscoveryResult.of(List.of(), DiscoveryProviderStatus.EMPTY);
        if (!requestGate.tryAcquire()) return ExternalDiscoveryResult.of(List.of(), DiscoveryProviderStatus.THROTTLED);
        try {
            List<NominatimPlace> places = client.get().uri(uriBuilder -> uriBuilder
                .path("/lookup")
                .queryParam("format", "jsonv2")
                .queryParam("addressdetails", 1)
                .queryParam("namedetails", 1)
                .queryParam("extratags", 1)
                .queryParam("osm_ids", lookupId)
                .build())
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
            if (places == null) return invalidResponse();
            List<ExternalSociety> result = toResidentialSocieties(places).stream()
                .filter(place -> place.externalPlaceId().equals(externalPlaceId))
                .toList();
            if (!result.isEmpty()) cache.cachePlace(result.get(0));
            return ExternalDiscoveryResult.of(result,
                result.isEmpty() ? DiscoveryProviderStatus.EMPTY : DiscoveryProviderStatus.SUCCESS);
        } catch (RestClientException exception) {
            return failed(exception, "place lookup");
        }
    }

    /** Resolves locality/city only after an explicit nearby search; rounded coordinates are cached for ten minutes. */
    public synchronized LocationContext reverseGeocode(double latitude, double longitude) {
        if (!enabled || !validCoordinates(latitude, longitude)) return LocationContext.empty();
        String cacheKey = String.format(Locale.ROOT, "nominatim:reverse:%.3f:%.3f", latitude, longitude);
        var cached = cache.search(cacheKey);
        if (cached.isPresent()) {
            ExternalDiscoveryResult result = cached.get();
            return new LocationContext(result.locality(), result.city());
        }
        // Nearby discovery may have just used Overpass. Wait at most 1.1 seconds to honor the shared public-service rate limit.
        if (!requestGate.tryAcquire(Duration.ofMillis(1_100))) return LocationContext.empty();

        try {
            Map<String, Object> response = client.get().uri(uriBuilder -> uriBuilder
                .path("/reverse")
                .queryParam("format", "jsonv2")
                .queryParam("addressdetails", 1)
                .queryParam("zoom", 10)
                .queryParam("lat", String.format(Locale.ROOT, "%.6f", latitude))
                .queryParam("lon", String.format(Locale.ROOT, "%.6f", longitude))
                .build())
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
            if (response == null || !(response.get("address") instanceof Map<?, ?> address)) {
                log.warn("OpenStreetMap reverse lookup returned an invalid response");
                return LocationContext.empty();
            }
            String locality = addressValue(address, "neighbourhood", "suburb", "quarter", "city_district", "residential");
            String city = addressValue(address, "city", "town", "village", "municipality", "county");
            ExternalDiscoveryResult result = new ExternalDiscoveryResult(List.of(),
                locality.isBlank() && city.isBlank() ? DiscoveryProviderStatus.EMPTY : DiscoveryProviderStatus.SUCCESS,
                locality, city);
            cache.cacheSearch(cacheKey, result);
            return new LocationContext(locality, city);
        } catch (RestClientException exception) {
            DiscoveryProviderStatus status = classifyFailure(exception);
            log.warn("OpenStreetMap reverse lookup failed with status {}", status);
            return LocationContext.empty();
        }
    }

    private static String addressValue(Map<?, ?> address, String... keys) {
        for (String key : keys) {
            Object value = address.get(key);
            if (value instanceof String text && !text.isBlank()) return text.trim();
        }
        return "";
    }

    private static boolean validCoordinates(double latitude, double longitude) {
        return Double.isFinite(latitude) && Double.isFinite(longitude)
            && latitude >= -90 && latitude <= 90 && longitude >= -180 && longitude <= 180;
    }

    static String formatViewbox(double west, double north, double east, double south) {
        return String.format(Locale.ROOT, "%.6f,%.6f,%.6f,%.6f", west, north, east, south);
    }

    static ResidentialClassification classify(NominatimPlace place) {
        if (place == null) return ResidentialClassification.NON_RESIDENTIAL;
        String category = first(place.category(), place.legacyCategory()).toLowerCase(Locale.ROOT);
        String type = first(place.type(), place.addressType()).toLowerCase(Locale.ROOT);
        Map<String, String> tags = place.extratags() == null ? Collections.emptyMap() : place.extratags();
        String tourism = first(tags, "tourism").toLowerCase(Locale.ROOT);
        String accommodation = first(tags, "accommodation").toLowerCase(Locale.ROOT);
        if (List.of("hotel", "motel", "guest_house", "hostel", "resort", "camp_site", "caravan_site",
                "alpine_hut").contains(tourism)
            || List.of("hotel", "motel", "guest_house", "hostel", "resort").contains(type)
            || List.of("hotel", "guest_house", "hostel", "resort").contains(accommodation)) {
            return ResidentialClassification.NON_RESIDENTIAL;
        }
        if ((category.equals("healthcare") && !type.equals("apartment"))
            || (category.equals("leisure") && !type.equals("apartment"))
            || List.of("hospital","clinic","blood_bank","school","university","park","restaurant","supermarket")
                .contains(type)) return ResidentialClassification.NON_RESIDENTIAL;
        boolean clear = (category.equals("place") && List.of("residential", "neighbourhood", "neighborhood", "suburb",
                "quarter", "city_block", "housing_estate", "locality").contains(type))
            || (category.equals("landuse") && type.equals("residential"))
            || (category.equals("building") && List.of("apartments", "residential", "dormitory").contains(type))
            || (category.equals("residential") && List.of("residential", "apartments", "housing").contains(type))
            || List.of("residential", "apartments", "dormitory").contains(first(tags, "building").toLowerCase(Locale.ROOT))
            || List.of("residential", "apartments", "housing").contains(first(tags, "residential").toLowerCase(Locale.ROOT))
            || "residential".equalsIgnoreCase(first(tags, "landuse"));
        if (clear) return ResidentialClassification.CLEAR_RESIDENTIAL;
        // Nominatim can label an ordinary apartment as tourism=apartment. Keep it discoverable, but require
        // a resident's explicit declaration before persisting it as a society.
        if (type.equals("apartment") || tourism.equals("apartment")) {
            return ResidentialClassification.AMBIGUOUS_APARTMENT;
        }
        return ResidentialClassification.NON_RESIDENTIAL;
    }

    static boolean isResidential(NominatimPlace place) {
        return classify(place) != ResidentialClassification.NON_RESIDENTIAL;
    }

    private List<ExternalSociety> toResidentialSocieties(List<NominatimPlace> places) {
        return places.stream()
            .filter(NominatimClient::isResidential)
            .map(this::toSociety)
            .filter(java.util.Objects::nonNull)
            .distinct()
            .toList();
    }

    private ExternalSociety toSociety(NominatimPlace place) {
        if (place.osmType() == null || place.osmId() == null || place.displayName() == null
            || place.lat() == null || place.lon() == null) return null;
        String name = placeName(place);
        if (name.isBlank()) return null;
        try {
            double latitude = Double.parseDouble(place.lat());
            double longitude = Double.parseDouble(place.lon());
            if (!Double.isFinite(latitude) || !Double.isFinite(longitude)
                || latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) return null;
            Map<String, String> address = place.address() == null ? Collections.emptyMap() : place.address();
            String locality = first(address, "suburb", "neighbourhood", "village", "town", "city_district");
            String city = first(address, "city", "municipality", "town", "state_district");
            String pinCode = first(address, "postcode");
            if (locality.isBlank()) locality = city.isBlank() ? "Unknown locality" : city;
            if (city.isBlank()) city = locality;
            if (pinCode.isBlank()) pinCode = "UNKNOWN";
            String osmType = normalizeOsmType(place.osmType());
            if (osmType == null) return null;
            return new ExternalSociety(osmType + ":" + place.osmId(), trim(name, 255),
                trim(place.displayName(), 2048), trim(locality, 255), trim(city, 255),
                trim(pinCode, 32), latitude, longitude, classify(place));
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static String placeName(NominatimPlace place) {
        if (place.name() != null && !place.name().isBlank()) return place.name().trim();
        if (place.nameDetails() == null) return "";
        return first(place.nameDetails(), "name:en", "name", "name:hi", "official_name", "short_name");
    }

    private ExternalDiscoveryResult failed(RestClientException exception, String operation) {
        DiscoveryProviderStatus status = classifyFailure(exception);
        // Provider exception messages can contain the query URL, so only the failure class is logged.
        log.warn("OpenStreetMap {} failed with status {}", operation, status);
        return ExternalDiscoveryResult.of(List.of(), status);
    }

    static DiscoveryProviderStatus classifyFailure(RestClientException exception) {
        if (exception instanceof RestClientResponseException) return DiscoveryProviderStatus.HTTP_REJECTED;
        if (exception instanceof ResourceAccessException) {
            Throwable cause = rootCause(exception);
            if (cause instanceof SocketTimeoutException || cause instanceof HttpTimeoutException) {
                return DiscoveryProviderStatus.TIMEOUT;
            }
            if (cause instanceof UnknownHostException || cause instanceof ConnectException) {
                return DiscoveryProviderStatus.CONNECTIVITY_FAILURE;
            }
            return DiscoveryProviderStatus.CONNECTIVITY_FAILURE;
        }
        if (rootCause(exception) instanceof com.fasterxml.jackson.core.JsonProcessingException
            || rootCause(exception) instanceof org.springframework.http.converter.HttpMessageNotReadableException) {
            return DiscoveryProviderStatus.INVALID_RESPONSE;
        }
        return DiscoveryProviderStatus.INVALID_RESPONSE;
    }

    private static Throwable rootCause(Throwable exception) {
        Throwable current = exception;
        while (current.getCause() != null && current.getCause() != current) current = current.getCause();
        return current;
    }

    private static ExternalDiscoveryResult invalidResponse() {
        return ExternalDiscoveryResult.of(List.of(), DiscoveryProviderStatus.INVALID_RESPONSE);
    }

    static String lookupIdentifier(String externalPlaceId) {
        if (externalPlaceId == null) return null;
        String[] parts = externalPlaceId.trim().toUpperCase(Locale.ROOT).split(":", -1);
        if (parts.length != 2 || !parts[1].matches("[1-9][0-9]{0,18}")) return null;
        String prefix = switch (parts[0]) {
            case "NODE" -> "N";
            case "WAY" -> "W";
            case "RELATION" -> "R";
            default -> null;
        };
        return prefix == null ? null : prefix + parts[1];
    }

    private static String normalizeOsmType(String type) {
        return switch (type.toLowerCase(Locale.ROOT)) {
            case "node", "n" -> "NODE";
            case "way", "w" -> "WAY";
            case "relation", "r" -> "RELATION";
            default -> null;
        };
    }

    private static String first(Map<String, String> values, String... keys) {
        for (String key : keys) {
            String value = values.get(key);
            if (value != null && !value.isBlank()) return value.trim();
        }
        return "";
    }

    private static String first(String... values) {
        for (String value : values) if (value != null && !value.isBlank()) return value.trim();
        return "";
    }

    private static String trim(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    private record NominatimPlace(
        @JsonProperty("osm_type") String osmType,
        @JsonProperty("osm_id") Long osmId,
        @JsonProperty("display_name") String displayName,
        String lat,
        String lon,
        String category,
        @JsonProperty("class") String legacyCategory,
        String type,
        @JsonProperty("addresstype") String addressType,
        String name,
        @JsonProperty("namedetails") Map<String, String> nameDetails,
        @JsonProperty("extratags") Map<String, String> extratags,
        Map<String, String> address
    ) {}
}
