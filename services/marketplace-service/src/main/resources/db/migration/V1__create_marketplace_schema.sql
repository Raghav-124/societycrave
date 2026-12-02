CREATE TABLE societycrave_chefs (
    id char(36) PRIMARY KEY,
    user_id char(36) NOT NULL,
    society_id char(36) NOT NULL,
    display_name varchar(255) NOT NULL,
    profile_photo_url varchar(2048),
    bio varchar(2000) NOT NULL,
    cuisine_specialties varchar(1000) NOT NULL,
    food_categories varchar(1000) NOT NULL,
    pickup_instructions varchar(1000) NOT NULL,
    created_at timestamp(6) NOT NULL,
    updated_at timestamp(6) NOT NULL,
    CONSTRAINT uk_sc_marketplace_chef_user UNIQUE (user_id)
);

CREATE INDEX idx_sc_marketplace_chef_society ON societycrave_chefs (society_id);

CREATE TABLE societycrave_listings (
    id char(36) PRIMARY KEY,
    chef_id char(36) NOT NULL,
    society_id char(36) NOT NULL,
    title varchar(255) NOT NULL,
    description varchar(2000) NOT NULL,
    price_paise int NOT NULL,
    inventory_quantity int NOT NULL,
    reserved_quantity int NOT NULL DEFAULT 0,
    fulfilled_quantity int NOT NULL DEFAULT 0,
    pickup_instructions varchar(1000),
    status varchar(32) NOT NULL,
    created_at timestamp(6) NOT NULL,
    updated_at timestamp(6) NOT NULL,
    CONSTRAINT fk_sc_marketplace_listing_chef FOREIGN KEY (chef_id) REFERENCES societycrave_chefs (id),
    CONSTRAINT ck_sc_marketplace_listing_price CHECK (price_paise > 0),
    CONSTRAINT ck_sc_marketplace_listing_inventory CHECK (inventory_quantity >= 0),
    CONSTRAINT ck_sc_marketplace_listing_reserved CHECK (reserved_quantity >= 0),
    CONSTRAINT ck_sc_marketplace_listing_fulfilled CHECK (fulfilled_quantity >= 0),
    CONSTRAINT ck_sc_marketplace_listing_committed CHECK (inventory_quantity >= reserved_quantity + fulfilled_quantity)
);

CREATE INDEX idx_sc_marketplace_listing_society_status ON societycrave_listings (society_id, status);

CREATE TABLE societycrave_orders (
    id char(36) PRIMARY KEY,
    resident_user_id char(36) NOT NULL,
    chef_id char(36) NOT NULL,
    society_id char(36) NOT NULL,
    listing_id char(36) NOT NULL,
    quantity int NOT NULL,
    unit_price_paise int NOT NULL,
    listing_title_snapshot varchar(255) NOT NULL,
    chef_display_name_snapshot varchar(255) NOT NULL,
    pickup_instructions_snapshot varchar(1000),
    resident_unit_number_snapshot varchar(128),
    status varchar(32) NOT NULL,
    payment_method varchar(32) NOT NULL,
    payment_status varchar(32) NOT NULL,
    created_at timestamp(6) NOT NULL,
    updated_at timestamp(6) NOT NULL,
    CONSTRAINT fk_sc_marketplace_order_chef FOREIGN KEY (chef_id) REFERENCES societycrave_chefs (id),
    CONSTRAINT fk_sc_marketplace_order_listing FOREIGN KEY (listing_id) REFERENCES societycrave_listings (id),
    CONSTRAINT ck_sc_marketplace_order_quantity CHECK (quantity > 0),
    CONSTRAINT ck_sc_marketplace_order_price CHECK (unit_price_paise > 0)
);

CREATE INDEX idx_sc_marketplace_order_resident ON societycrave_orders (resident_user_id, created_at);
CREATE INDEX idx_sc_marketplace_order_chef ON societycrave_orders (chef_id, created_at);

CREATE TABLE societycrave_payments (
    id char(36) PRIMARY KEY,
    order_id char(36) NOT NULL,
    provider varchar(32) NOT NULL,
    provider_order_id varchar(128),
    provider_payment_id varchar(128),
    amount_paise int NOT NULL,
    status varchar(32) NOT NULL,
    signature_verified boolean NOT NULL DEFAULT false,
    created_at timestamp(6) NOT NULL,
    updated_at timestamp(6) NOT NULL,
    CONSTRAINT uk_sc_marketplace_payment_order UNIQUE (order_id),
    CONSTRAINT uk_sc_marketplace_payment_provider_order UNIQUE (provider_order_id),
    CONSTRAINT fk_sc_marketplace_payment_order FOREIGN KEY (order_id) REFERENCES societycrave_orders (id)
);

CREATE TABLE societycrave_payment_webhook_events (
    id char(36) PRIMARY KEY,
    provider varchar(32) NOT NULL,
    provider_event_id varchar(255) NOT NULL,
    received_at timestamp(6) NOT NULL,
    CONSTRAINT uk_sc_marketplace_webhook_event UNIQUE (provider, provider_event_id)
);
