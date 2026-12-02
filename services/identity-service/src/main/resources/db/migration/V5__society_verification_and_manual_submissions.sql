ALTER TABLE societycrave_societies
    ADD COLUMN verification_status varchar(32) NOT NULL DEFAULT 'OSM_RESIDENTIAL',
    ADD COLUMN manual_submission_key varchar(64),
    ADD COLUMN created_by_user_id uuid REFERENCES societycrave_users (id),
    ADD COLUMN state varchar(128),
    ADD COLUMN residential_classification varchar(32);

CREATE UNIQUE INDEX uk_sc_identity_manual_submission_key
    ON societycrave_societies (manual_submission_key)
    WHERE manual_submission_key IS NOT NULL;

CREATE INDEX idx_sc_identity_society_moderation
    ON societycrave_societies (source, verification_status, created_at);
