ALTER TABLE societycrave_users
    ADD COLUMN avatar_preference varchar(16) NOT NULL DEFAULT 'AUTO',
    ADD CONSTRAINT ck_sc_identity_avatar_preference
        CHECK (avatar_preference IN ('AUTO', 'INITIALS'));

CREATE TABLE societycrave_user_profile_photos (
    user_id uuid PRIMARY KEY REFERENCES societycrave_users(id) ON DELETE CASCADE,
    content_type varchar(32) NOT NULL CHECK (content_type = 'image/jpeg'),
    image_data bytea NOT NULL CHECK (octet_length(image_data) BETWEEN 1 AND 524288),
    updated_at timestamp with time zone NOT NULL DEFAULT now()
);
