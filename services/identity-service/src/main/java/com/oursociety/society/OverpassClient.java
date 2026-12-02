package com.oursociety.society;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** Queries only a user's bounded nearby region for named residential OSM features. */
@Component
public class OverpassClient {
    private static final Logger log = LoggerFactory.getLogger(OverpassClient.class);
    private static final double EARTH_RADIUS_KM = 6371.0088;
    private static final double CACHE_MARGIN_KM = 0.1;
    private static final int RESULT_LIMIT = 100;

    private final RestClient client;
    private final boolean enabled;
    private final OpenStreetMapRequestGate requestGate;
    private final SocietyDiscoveryCache cache;

    public OverpassClient(
        RestClient.Builder builder,
        @Value("${app.openstreetmap.overpass-url:https://overpass-api.de}") String baseUrl,
        @Value("${app.openstreetmap.user-agent:SocietyCrave/1.0 (local development)}") String userAgent,
        @Value("${app.openstreetmap.enabled:true}") boolean enabled,
        OpenStreetMapRequestGate requestGate,
        SocietyDiscoveryCache cache
    ) {
        this.enabled = enabled;
        this.requestGate = requestGate;
        this.cache = cache;
        this.client = builder.clone()
            .baseUrl(baseUrl)
            .defaultHeader("User-Agent", userAgent)
            .build();
    }

    public synchronized ExternalDiscoveryResult nearby(double latitude, double longitude, double radiusKm) {
        if (!enabled) return ExternalDiscoveryResult.of(List.of(), DiscoveryProviderStatus.DISABLED);
        String cacheKey = String.format(Locale.ROOT, "overpass:%.6f:%.6f:%.1f", latitude, longitude, radiusKm);
        var cached = cache.search(cacheKey);
        if (cached.isPresent()) return cached.get();
        if (!requestGate.tryAcquire()) return ExternalDiscoveryResult.of(List.of(), DiscoveryProviderStatus.THROTTLED);

        List<Box> boxes = boundingBoxes(latitude, longitude, radiusKm + CACHE_MARGIN_KM);
        String query = query(boxes);
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("data", query);
        try {
            OverpassResponse response = client.post().uri("/api/interpreter")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .accept(MediaType.APPLICATION_JSON)
                .body(form)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
            if (response == null || response.elements() == null) {
                return ExternalDiscoveryResult.of(List.of(), DiscoveryProviderStatus.INVALID_RESPONSE);
            }
            ExternalDiscoveryResult result = toDiscovery(response.elements(), latitude, longitude);
            cache.cacheSearch(cacheKey, result);
            return result;
        } catch (RestClientException exception) {
            DiscoveryProviderStatus status = NominatimClient.classifyFailure(exception);
            // Neither coordinates nor provider URLs are written to logs.
            log.warn("OpenStreetMap nearby discovery failed with status {}", status);
            return ExternalDiscoveryResult.of(List.of(), status);
        }
    }

    static String query(List<Box> boxes) {
        StringBuilder query = new StringBuilder("[out:json][timeout:8];(");
        for (Box box : boxes) {
            String bounds = box.overpassBounds();
            query.append("nwr[\"landuse\"=\"residential\"](").append(bounds).append(");")
                .append("nwr[\"building\"~\"^(apartments|residential|dormitory)$\"](").append(bounds).append(");")
                .append("nwr[\"residential\"~\"^(apartments|residential|housing)$\"](").append(bounds).append(");")
                // Some residential apartments are mistagged as tourism=apartment; accept only this
                // ambiguous subtype and keep hotels/guest houses outside the candidate set.
                .append("nwr[\"tourism\"=\"apartment\"](").append(bounds).append(");")
                .append("nwr[\"place\"~\"^(residential|neighbourhood|neighborhood|suburb|quarter|city_block|housing_estate|locality)$\"](")
                .append(bounds).append(");")
                // These named settlement labels supply approximate locality/city context, not society cards.
                .append("nwr[\"place\"~\"^(city|town|village|municipality)$\"](").append(bounds).append(");");
        }
        return query.append(");out center tags ").append(RESULT_LIMIT).append(';').toString();
    }

    static List<Box> boundingBoxes(double latitude, double longitude, double radiusKm) {
        double angularDistance = radiusKm / EARTH_RADIUS_KM;
        double latitudeRadians = Math.toRadians(latitude);
        double latitudeDelta = Math.toDegrees(angularDistance);
        double south = Math.max(-90, latitude - latitudeDelta);
        double north = Math.min(90, latitude + latitudeDelta);
        if (south <= -90 || north >= 90) return List.of(new Box(south, -180, north, 180));

        double ratio = Math.sin(angularDistance) / Math.cos(latitudeRadians);
        if (!Double.isFinite(ratio) || Math.abs(ratio) >= 1) return List.of(new Box(south, -180, north, 180));
        double longitudeDelta = Math.toDegrees(Math.asin(Math.abs(ratio)));
        double west = longitude - longitudeDelta;
        double east = longitude + longitudeDelta;
        if (west < -180) {
            return List.of(new Box(south, west + 360, north, 180), new Box(south, -180, north, east));
        }
        if (east > 180) {
            return List.of(new Box(south, west, north, 180), new Box(south, -180, north, east - 360));
        }
        return List.of(new Box(south, west, north, east));
    }

    private static ExternalDiscoveryResult toDiscovery(List<Element> elements, double latitude, double longitude) {
        List<Element> safeElements = elements.stream().filter(Objects::nonNull).toList();
        String locality = nearestPlaceName(safeElements, latitude, longitude,
            List.of("neighbourhood", "neighborhood", "suburb", "village"));
        String city = nearestPlaceName(safeElements, latitude, longitude,
            List.of("city", "town", "municipality", "village"));
        List<ExternalSociety> societies = safeElements.stream()
            .filter(OverpassClient::isResidential)
            .map(OverpassClient::toSociety)
            .filter(Objects::nonNull)
            .distinct()
            .sorted(Comparator.comparingDouble(place -> distance(latitude, longitude, place.latitude(), place.longitude())))
            .limit(RESULT_LIMIT)
            .toList();
        DiscoveryProviderStatus status = elements.size() >= RESULT_LIMIT || societies.size() >= RESULT_LIMIT
            ? DiscoveryProviderStatus.PARTIAL
            : societies.isEmpty() ? DiscoveryProviderStatus.EMPTY : DiscoveryProviderStatus.SUCCESS;
        return new ExternalDiscoveryResult(societies, status, locality, city);
    }

    static ResidentialClassification classify(Element element) {
        if (element == null || element.tags() == null || first(element.tags().get("name")).isBlank()) {
            return ResidentialClassification.NON_RESIDENTIAL;
        }
        Map<String, String> tags = element.tags();
        String place = first(tags.get("place")).toLowerCase(Locale.ROOT);
        String landuse = first(tags.get("landuse")).toLowerCase(Locale.ROOT);
        String building = first(tags.get("building")).toLowerCase(Locale.ROOT);
        String residential = first(tags.get("residential")).toLowerCase(Locale.ROOT);
        String tourism = first(tags.get("tourism")).toLowerCase(Locale.ROOT);
        if (List.of("hotel", "motel", "guest_house", "hostel", "resort", "camp_site", "caravan_site")
            .contains(tourism)) return ResidentialClassification.NON_RESIDENTIAL;
        if (List.of("hospital","clinic","blood_bank","school","university").contains(first(tags.get("amenity")).toLowerCase(Locale.ROOT))
            || !first(tags.get("leisure")).isBlank() && !List.of("residential","garden").contains(first(tags.get("leisure")).toLowerCase(Locale.ROOT)))
            return ResidentialClassification.NON_RESIDENTIAL;
        boolean clear = landuse.equals("residential")
            || List.of("apartments", "residential", "dormitory").contains(building)
            || List.of("apartments", "residential", "housing").contains(residential)
            || List.of("residential", "neighbourhood", "neighborhood", "suburb", "quarter",
                "city_block", "housing_estate", "locality").contains(place);
        if (clear) return ResidentialClassification.CLEAR_RESIDENTIAL;
        return tourism.equals("apartment")
            ? ResidentialClassification.AMBIGUOUS_APARTMENT : ResidentialClassification.NON_RESIDENTIAL;
    }

    static boolean isResidential(Element element) {
        return classify(element) != ResidentialClassification.NON_RESIDENTIAL;
    }

    private static ExternalSociety toSociety(Element element) {
        Map<String, String> tags = element.tags();
        double[] point = element.point();
        if (point == null || element.type() == null || element.id() <= 0) return null;
        String type = switch (element.type().toLowerCase(Locale.ROOT)) {
            case "node" -> "NODE";
            case "way" -> "WAY";
            case "relation" -> "RELATION";
            default -> null;
        };
        if (type == null || !validCoordinates(point[0], point[1])) return null;
        String name = first(tags.get("name"));
        String locality = first(tags.get("addr:neighbourhood"), tags.get("addr:suburb"), tags.get("addr:place"));
        String city = first(tags.get("addr:city"), tags.get("addr:town"), tags.get("addr:village"));
        String pinCode = first(tags.get("addr:postcode"));
        String street = first(tags.get("addr:street"));
        String houseNumber = first(tags.get("addr:housenumber"));
        String address = List.of(street, houseNumber).stream().filter(part -> !part.isBlank())
            .collect(java.util.stream.Collectors.joining(" "));
        if (address.isBlank()) address = name;
        return new ExternalSociety(type + ":" + element.id(), name, address, locality, city, pinCode,
            point[0], point[1], classify(element));
    }

    private static String nearestPlaceName(List<Element> elements, double latitude, double longitude, List<String> acceptedTypes) {
        return elements.stream()
            .filter(element -> element.tags() != null && acceptedTypes.contains(element.tags().get("place")))
            .filter(element -> first(element.tags().get("name")).length() > 0 && element.point() != null)
            .min(Comparator.comparingDouble(element -> distance(latitude, longitude, element.point()[0], element.point()[1])))
            .map(element -> element.tags().get("name"))
            .orElse("");
    }

    private static String first(String... values) {
        for (String value : values) if (value != null && !value.isBlank()) return value.trim();
        return "";
    }

    private static boolean validCoordinates(double latitude, double longitude) {
        return Double.isFinite(latitude) && Double.isFinite(longitude)
            && latitude >= -90 && latitude <= 90 && longitude >= -180 && longitude <= 180;
    }

    private static double distance(double latitude1, double longitude1, double latitude2, double longitude2) {
        double lat = Math.toRadians(latitude2 - latitude1);
        double lon = Math.toRadians(longitude2 - longitude1);
        double a = Math.sin(lat / 2) * Math.sin(lat / 2)
            + Math.cos(Math.toRadians(latitude1)) * Math.cos(Math.toRadians(latitude2))
            * Math.sin(lon / 2) * Math.sin(lon / 2);
        return EARTH_RADIUS_KM * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    private record OverpassResponse(List<Element> elements) {}
    static record Element(String type, long id, Double lat, Double lon, Center center, Map<String, String> tags) {
        double[] point() {
            if (lat != null && lon != null) return new double[]{lat, lon};
            if (center != null && center.lat() != null && center.lon() != null) {
                return new double[]{center.lat(), center.lon()};
            }
            return null;
        }
    }
    private record Center(Double lat, Double lon) {}
    static record Box(double south, double west, double north, double east) {
        String overpassBounds() {
            return String.format(Locale.ROOT, "%.6f,%.6f,%.6f,%.6f", south, west, north, east);
        }
    }
}
