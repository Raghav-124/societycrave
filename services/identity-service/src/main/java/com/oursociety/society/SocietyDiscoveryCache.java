package com.oursociety.society;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** Bounded, short-lived cache for explicit OSM searches and places selected from those results. */
@Component
public class SocietyDiscoveryCache {
    private static final long TTL_MILLIS = Duration.ofMinutes(10).toMillis();
    private static final int MAX_QUERIES = 128;
    private static final int MAX_PLACES = 512;

    private final Map<String, Cached<ExternalDiscoveryResult>> searches = lru(MAX_QUERIES);
    private final Map<String, Cached<ExternalSociety>> places = lru(MAX_PLACES);

    public synchronized Optional<ExternalDiscoveryResult> search(String key) {
        Cached<ExternalDiscoveryResult> value = searches.get(key);
        if (value == null) return Optional.empty();
        if (value.expiresAt() <= System.currentTimeMillis()) {
            searches.remove(key);
            return Optional.empty();
        }
        return Optional.of(value.value());
    }

    public synchronized void cacheSearch(String key, ExternalDiscoveryResult result) {
        if (result.status() != DiscoveryProviderStatus.SUCCESS && result.status() != DiscoveryProviderStatus.PARTIAL
            && result.status() != DiscoveryProviderStatus.EMPTY) return;
        searches.put(key, new Cached<>(result, System.currentTimeMillis() + TTL_MILLIS));
        result.societies().forEach(this::cachePlace);
    }

    public synchronized Optional<ExternalSociety> place(String externalPlaceId) {
        Cached<ExternalSociety> value = places.get(externalPlaceId);
        if (value == null) return Optional.empty();
        if (value.expiresAt() <= System.currentTimeMillis()) {
            places.remove(externalPlaceId);
            return Optional.empty();
        }
        return Optional.of(value.value());
    }

    public synchronized void cachePlace(ExternalSociety place) {
        places.put(place.externalPlaceId(), new Cached<>(place, System.currentTimeMillis() + TTL_MILLIS));
    }

    private static <K, V> Map<K, Cached<V>> lru(int limit) {
        return new LinkedHashMap<>(limit, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, Cached<V>> eldest) {
                return size() > limit;
            }
        };
    }

    private record Cached<T>(T value, long expiresAt) {}
}
