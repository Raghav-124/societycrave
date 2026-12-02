package com.oursociety.society;

import java.util.List;

/** Keeps provider health visible to the UI without hiding saved local results. */
public record ExternalDiscoveryResult(
    List<ExternalSociety> societies,
    DiscoveryProviderStatus status,
    String locality,
    String city
) {
    public ExternalDiscoveryResult {
        societies = List.copyOf(societies);
    }

    static ExternalDiscoveryResult of(List<ExternalSociety> places, DiscoveryProviderStatus status) {
        return new ExternalDiscoveryResult(places, status, "", "");
    }
}
