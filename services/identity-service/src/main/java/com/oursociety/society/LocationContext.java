package com.oursociety.society;

/** Approximate human-readable context returned for a user-selected map center. */
public record LocationContext(String locality, String city) {
    static LocationContext empty() {
        return new LocationContext("", "");
    }
}
