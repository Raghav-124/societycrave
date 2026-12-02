ALTER TABLE societycrave_listings
    ADD COLUMN food_category varchar(32) NOT NULL DEFAULT 'OTHER',
    ADD COLUMN food_type varchar(24) NOT NULL DEFAULT 'UNSPECIFIED',
    ADD COLUMN cuisine varchar(120),
    ADD COLUMN ingredients varchar(2000),
    ADD COLUMN allergen_information varchar(1000),
    ADD COLUMN pickup_available_from time(6),
    ADD COLUMN pickup_available_until time(6),
    ADD COLUMN photo_updated_at timestamp(6),
    ADD CONSTRAINT ck_sc_marketplace_food_category CHECK
        (food_category IN ('BREAKFAST','MEALS','THALI','SNACKS','DESSERTS','BAKERY','BEVERAGES','OTHER')),
    ADD CONSTRAINT ck_sc_marketplace_food_type CHECK
        (food_type IN ('VEGETARIAN','NON_VEGETARIAN','UNSPECIFIED'));

ALTER TABLE societycrave_chefs
    ADD COLUMN photo_updated_at timestamp(6);

CREATE TABLE societycrave_chef_photos (
    chef_id char(36) PRIMARY KEY,
    content_type varchar(32) NOT NULL DEFAULT 'image/jpeg',
    image_data mediumblob NOT NULL,
    updated_at timestamp(6) NOT NULL,
    CONSTRAINT fk_sc_chef_photo_chef FOREIGN KEY (chef_id) REFERENCES societycrave_chefs(id) ON DELETE CASCADE,
    CONSTRAINT ck_sc_chef_photo_size CHECK (OCTET_LENGTH(image_data) BETWEEN 1 AND 524288)
);

CREATE TABLE societycrave_listing_photos (
    listing_id char(36) PRIMARY KEY,
    content_type varchar(32) NOT NULL DEFAULT 'image/jpeg',
    image_data mediumblob NOT NULL,
    updated_at timestamp(6) NOT NULL,
    CONSTRAINT fk_sc_listing_photo_listing FOREIGN KEY (listing_id) REFERENCES societycrave_listings(id) ON DELETE CASCADE,
    CONSTRAINT ck_sc_listing_photo_size CHECK (OCTET_LENGTH(image_data) BETWEEN 1 AND 524288)
);
