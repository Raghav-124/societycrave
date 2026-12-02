package com.oursociety.society;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;

/** Identity-owned society discovery record; OSM source and external id provide import deduplication. */
@Entity
@Table(
    name = "societycrave_societies",
    indexes = {
        @Index(name = "idx_sc_identity_society_search", columnList = "city,locality,name"),
        @Index(name = "idx_sc_identity_society_geohash", columnList = "geohash"),
        @Index(name = "idx_sc_identity_society_coordinates", columnList = "latitude,longitude")
    },
    uniqueConstraints = @UniqueConstraint(
        name = "uk_sc_identity_society_external",
        columnNames = {"source", "external_place_id"}
    )
)
public class Society {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(nullable = false) private String name;
    @Column(length = 2048) private String address;
    @Column(nullable = false) private String locality;
    @Column(nullable = false) private String city;
    @Column(length = 128) private String state;
    @Column(name = "pin_code", nullable = false, length = 32) private String pinCode;
    private Double latitude;
    private Double longitude;
    @Column(length = 12) private String geohash;
    @Column(nullable = false, length = 32) private String source;
    @Column(name = "external_place_id", length = 255) private String externalPlaceId;
    @Column(name = "verification_status", nullable = false, length = 32) private String verificationStatus = "OSM_RESIDENTIAL";
    @Column(name = "manual_submission_key", length = 64) private String manualSubmissionKey;
    @Column(name = "created_by_user_id") private UUID createdByUserId;
    @Column(name = "residential_classification", length = 32) private String residentialClassification;
    @Column(nullable = false) private Instant createdAt = Instant.now();
    @Column(nullable = false) private Instant updatedAt = Instant.now();
    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();

        if (createdAt == null) {
            createdAt = now;
        }

        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }
    protected Society() {}

    public Society(
        String name,
        String address,
        String locality,
        String city,
        String pinCode,
        Double latitude,
        Double longitude,
        String source,
        String externalPlaceId
    ) {
        this.name = name;
        this.address = address;
        this.locality = locality;
        this.city = city;
        this.pinCode = pinCode;
        this.latitude = latitude;
        this.longitude = longitude;
        this.source = source;
        this.externalPlaceId = externalPlaceId;
        this.geohash = latitude != null && longitude != null ? Geohash.encode(latitude, longitude, 5) : null;
    }

    public Society(String name, String address, String locality, String city, String pinCode,
                   Double latitude, Double longitude, String source, String externalPlaceId,
                   String verificationStatus, String manualSubmissionKey, UUID createdByUserId,
                   String state, String residentialClassification) {
        this(name, address, locality, city, pinCode, latitude, longitude, source, externalPlaceId);
        this.verificationStatus = verificationStatus;
        this.manualSubmissionKey = manualSubmissionKey;
        this.createdByUserId = createdByUserId;
        this.state = state;
        this.residentialClassification = residentialClassification;
    }

    public UUID getId(){return id;}
    public String getName(){return name;}
    public String getAddress(){return address;}
    public String getLocality(){return locality;}
    public String getCity(){return city;}
    public String getState(){return state;}
    public String getPinCode(){return pinCode;}
    public Double getLatitude(){return latitude;}
    public Double getLongitude(){return longitude;}
    public String getGeohash(){return geohash;}
    public String getSource(){return source;}
    public String getExternalPlaceId(){return externalPlaceId;}
    public String getVerificationStatus(){return verificationStatus;}
    public String getManualSubmissionKey(){return manualSubmissionKey;}
    public UUID getCreatedByUserId(){return createdByUserId;}
    public String getResidentialClassification(){return residentialClassification;}
    public void setVerificationStatus(String verificationStatus){this.verificationStatus=verificationStatus;}
    public Instant getCreatedAt(){return createdAt;}
    public Instant getUpdatedAt(){return updatedAt;}
}
