package com.oursociety.society;

/** Describes the provider outcome separately from whether saved societies matched locally. */
public enum DiscoveryProviderStatus {
    SUCCESS,
    PARTIAL,
    EMPTY,
    DISABLED,
    THROTTLED,
    TIMEOUT,
    HTTP_REJECTED,
    INVALID_RESPONSE,
    CONNECTIVITY_FAILURE
}
