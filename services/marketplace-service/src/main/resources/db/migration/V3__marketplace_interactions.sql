CREATE TABLE societycrave_chat_messages (
    id char(36) PRIMARY KEY,
    order_id char(36) NOT NULL,
    sender_user_id char(36) NOT NULL,
    body varchar(2000) NOT NULL,
    created_at timestamp(6) NOT NULL,
    read_at timestamp(6),
    CONSTRAINT fk_sc_chat_order FOREIGN KEY (order_id) REFERENCES societycrave_orders(id)
);
CREATE INDEX idx_sc_chat_history ON societycrave_chat_messages(order_id, created_at, id);
CREATE INDEX idx_sc_chat_unread ON societycrave_chat_messages(order_id, sender_user_id, read_at);

CREATE TABLE societycrave_notifications (
    id char(36) PRIMARY KEY,
    recipient_user_id char(36) NOT NULL,
    event_key varchar(191) NOT NULL,
    event_type varchar(48) NOT NULL,
    title varchar(160) NOT NULL,
    message varchar(500) NOT NULL,
    resource_type varchar(48) NOT NULL,
    resource_id char(36) NOT NULL,
    created_at timestamp(6) NOT NULL,
    read_at timestamp(6),
    CONSTRAINT uk_sc_notification_event UNIQUE(recipient_user_id, event_key)
);
CREATE INDEX idx_sc_notification_inbox ON societycrave_notifications(recipient_user_id, created_at, id);

CREATE TABLE societycrave_reviews (
    id char(36) PRIMARY KEY,
    order_id char(36) NOT NULL,
    resident_user_id char(36) NOT NULL,
    chef_id char(36) NOT NULL,
    listing_id char(36) NOT NULL,
    rating tinyint NOT NULL,
    body varchar(2000),
    moderation_status varchar(24) NOT NULL DEFAULT 'VISIBLE',
    created_at timestamp(6) NOT NULL,
    updated_at timestamp(6) NOT NULL,
    CONSTRAINT uk_sc_review_order UNIQUE(order_id),
    CONSTRAINT fk_sc_review_order FOREIGN KEY(order_id) REFERENCES societycrave_orders(id),
    CONSTRAINT fk_sc_review_chef FOREIGN KEY(chef_id) REFERENCES societycrave_chefs(id),
    CONSTRAINT fk_sc_review_listing FOREIGN KEY(listing_id) REFERENCES societycrave_listings(id),
    CONSTRAINT ck_sc_review_rating CHECK(rating BETWEEN 1 AND 5)
);
CREATE INDEX idx_sc_review_chef ON societycrave_reviews(chef_id, moderation_status, created_at);
CREATE INDEX idx_sc_review_listing ON societycrave_reviews(listing_id, moderation_status, created_at);

CREATE TABLE societycrave_favourites (
    id char(36) PRIMARY KEY,
    user_id char(36) NOT NULL,
    listing_id char(36),
    chef_id char(36),
    created_at timestamp(6) NOT NULL,
    CONSTRAINT fk_sc_favourite_listing FOREIGN KEY(listing_id) REFERENCES societycrave_listings(id),
    CONSTRAINT fk_sc_favourite_chef FOREIGN KEY(chef_id) REFERENCES societycrave_chefs(id),
    CONSTRAINT ck_sc_favourite_target CHECK((listing_id IS NULL) <> (chef_id IS NULL)),
    CONSTRAINT uk_sc_favourite_listing UNIQUE(user_id, listing_id),
    CONSTRAINT uk_sc_favourite_chef UNIQUE(user_id, chef_id)
);
CREATE INDEX idx_sc_favourites_user ON societycrave_favourites(user_id, created_at);

CREATE TABLE societycrave_pickup_verifications (
    order_id char(36) PRIMARY KEY,
    code_hmac char(64) NOT NULL,
    expires_at timestamp(6) NOT NULL,
    attempts int NOT NULL DEFAULT 0,
    generation int NOT NULL DEFAULT 1,
    verified_at timestamp(6),
    updated_at timestamp(6) NOT NULL,
    CONSTRAINT fk_sc_pickup_order FOREIGN KEY(order_id) REFERENCES societycrave_orders(id),
    CONSTRAINT ck_sc_pickup_attempts CHECK(attempts >= 0)
);

CREATE TABLE societycrave_customization_groups (
    id char(36) PRIMARY KEY,
    listing_id char(36) NOT NULL,
    name varchar(120) NOT NULL,
    required boolean NOT NULL,
    min_selections int NOT NULL,
    max_selections int NOT NULL,
    allows_multiple boolean NOT NULL,
    sort_order int NOT NULL DEFAULT 0,
    CONSTRAINT fk_sc_custom_group_listing FOREIGN KEY(listing_id) REFERENCES societycrave_listings(id) ON DELETE CASCADE,
    CONSTRAINT ck_sc_custom_group_limits CHECK(min_selections >= 0 AND max_selections >= min_selections AND max_selections <= 20)
);
CREATE INDEX idx_sc_custom_group_listing ON societycrave_customization_groups(listing_id, sort_order);
CREATE TABLE societycrave_customization_options (
    id char(36) PRIMARY KEY,
    group_id char(36) NOT NULL,
    label varchar(120) NOT NULL,
    price_adjustment_paise int NOT NULL DEFAULT 0,
    active boolean NOT NULL DEFAULT true,
    sort_order int NOT NULL DEFAULT 0,
    CONSTRAINT fk_sc_custom_option_group FOREIGN KEY(group_id) REFERENCES societycrave_customization_groups(id) ON DELETE CASCADE,
    CONSTRAINT ck_sc_custom_option_price CHECK(price_adjustment_paise >= 0)
);
CREATE INDEX idx_sc_custom_option_group ON societycrave_customization_options(group_id, active, sort_order);

ALTER TABLE societycrave_orders
    ADD COLUMN customization_snapshot text,
    ADD COLUMN special_instructions varchar(1000);
