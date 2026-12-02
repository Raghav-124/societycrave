CREATE INDEX idx_sc_identity_society_coordinates
    ON societycrave_societies (latitude, longitude)
    WHERE latitude IS NOT NULL AND longitude IS NOT NULL;
