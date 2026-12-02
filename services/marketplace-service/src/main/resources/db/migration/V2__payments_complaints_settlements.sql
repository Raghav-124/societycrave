CREATE TABLE societycrave_complaints (
    id char(36) PRIMARY KEY,
    reference varchar(32) NOT NULL,
    created_by_user_id char(36) NOT NULL,
    order_id char(36),
    category varchar(32) NOT NULL,
    description varchar(4000) NOT NULL,
    status varchar(32) NOT NULL,
    created_at timestamp(6) NOT NULL,
    updated_at timestamp(6) NOT NULL,
    CONSTRAINT uk_sc_complaint_reference UNIQUE (reference),
    CONSTRAINT fk_sc_complaint_order FOREIGN KEY (order_id) REFERENCES societycrave_orders (id)
);
CREATE INDEX idx_sc_complaint_creator ON societycrave_complaints (created_by_user_id, created_at);
CREATE INDEX idx_sc_complaint_status ON societycrave_complaints (status, created_at);

CREATE TABLE societycrave_complaint_history (
    id char(36) PRIMARY KEY,
    complaint_id char(36) NOT NULL,
    actor_user_id char(36) NOT NULL,
    from_status varchar(32),
    to_status varchar(32) NOT NULL,
    note varchar(4000) NOT NULL,
    created_at timestamp(6) NOT NULL,
    CONSTRAINT fk_sc_complaint_history_complaint FOREIGN KEY (complaint_id) REFERENCES societycrave_complaints (id)
);
CREATE INDEX idx_sc_complaint_history ON societycrave_complaint_history (complaint_id, created_at);

CREATE TABLE societycrave_chef_settlements (
    id char(36) PRIMARY KEY,
    order_id char(36) NOT NULL,
    chef_user_id char(36) NOT NULL,
    amount_paise bigint NOT NULL,
    external_reference varchar(128) NOT NULL,
    recorded_by_user_id char(36) NOT NULL,
    note varchar(1000) NOT NULL,
    recorded_at timestamp(6) NOT NULL,
    CONSTRAINT uk_sc_settlement_order UNIQUE (order_id),
    CONSTRAINT fk_sc_settlement_order FOREIGN KEY (order_id) REFERENCES societycrave_orders (id),
    CONSTRAINT ck_sc_settlement_amount CHECK (amount_paise > 0)
);
CREATE INDEX idx_sc_settlement_chef ON societycrave_chef_settlements (chef_user_id, recorded_at);

ALTER TABLE societycrave_orders
    ADD COLUMN cancelled_by_user_id char(36),
    ADD COLUMN cancellation_reason varchar(512),
    ADD COLUMN cancelled_at timestamp(6);

CREATE TABLE societycrave_refunds (
    id char(36) PRIMARY KEY,
    payment_id char(36) NOT NULL,
    order_id char(36) NOT NULL,
    requested_by_user_id char(36) NOT NULL,
    amount_paise bigint NOT NULL,
    reason varchar(512) NOT NULL,
    idempotency_key varchar(64) NOT NULL,
    provider_refund_id varchar(128),
    status varchar(32) NOT NULL,
    created_at timestamp(6) NOT NULL,
    updated_at timestamp(6) NOT NULL,
    CONSTRAINT uk_sc_refund_idempotency UNIQUE (idempotency_key),
    CONSTRAINT uk_sc_refund_provider_id UNIQUE (provider_refund_id),
    CONSTRAINT fk_sc_refund_payment FOREIGN KEY (payment_id) REFERENCES societycrave_payments (id),
    CONSTRAINT fk_sc_refund_order FOREIGN KEY (order_id) REFERENCES societycrave_orders (id),
    CONSTRAINT ck_sc_refund_amount CHECK (amount_paise > 0)
);
CREATE INDEX idx_sc_refund_status ON societycrave_refunds (status, created_at);

CREATE TABLE societycrave_admin_action_audit (
    id char(36) PRIMARY KEY,
    actor_user_id char(36) NOT NULL,
    action varchar(64) NOT NULL,
    target_type varchar(64) NOT NULL,
    target_id varchar(64) NOT NULL,
    detail varchar(1000) NOT NULL,
    created_at timestamp(6) NOT NULL
);
CREATE INDEX idx_sc_admin_audit_created ON societycrave_admin_action_audit (created_at);
