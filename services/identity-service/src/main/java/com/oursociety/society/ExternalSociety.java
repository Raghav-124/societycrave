package com.oursociety.society;

/** Canonical residential place data obtained and validated by the Identity service. */
public record ExternalSociety(
    String externalPlaceId,
    String name,
    String address,
    String locality,
    String city,
    String pinCode,
    double latitude,
    double longitude,
    ResidentialClassification classification
) {
    public ExternalSociety(String externalPlaceId, String name, String address, String locality, String city,
                           String pinCode, double latitude, double longitude) {
        this(externalPlaceId, name, address, locality, city, pinCode, latitude, longitude,
            ResidentialClassification.CLEAR_RESIDENTIAL);
    }
}
