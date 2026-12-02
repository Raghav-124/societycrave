ALTER TABLE societycrave_orders
    ADD COLUMN accepted_at timestamp(6),
    ADD COLUMN preparing_at timestamp(6),
    ADD COLUMN ready_for_pickup_at timestamp(6),
    ADD COLUMN fulfilled_at timestamp(6),
    ADD COLUMN cancellation_policy_version varchar(32),
    ADD COLUMN cancellation_policy_acknowledged_at timestamp(6),
    ADD COLUMN cancellation_free_window_minutes int,
    ADD COLUMN cancellation_after_window_percent int,
    ADD COLUMN cancellation_ready_percent int,
    ADD COLUMN cancellation_charge_paise bigint,
    ADD COLUMN cancellation_refund_paise bigint,
    ADD COLUMN cancellation_waived_by_user_id char(36),
    ADD COLUMN cancellation_waived_at timestamp(6),
    ADD COLUMN cancellation_waiver_reason varchar(512);

CREATE TABLE societycrave_cash_cancellation_assessments (
    id char(36) PRIMARY KEY,
    order_id char(36) NOT NULL,
    amount_paise bigint NOT NULL,
    policy_version varchar(32) NOT NULL,
    reason varchar(128) NOT NULL,
    status varchar(16) NOT NULL DEFAULT 'ASSESSED',
    created_at timestamp(6) NOT NULL,
    waived_by_user_id char(36),
    waived_at timestamp(6),
    waiver_reason varchar(512),
    CONSTRAINT uk_sc_cash_cancel_assessment_order UNIQUE (order_id),
    CONSTRAINT fk_sc_cash_cancel_assessment_order FOREIGN KEY (order_id) REFERENCES societycrave_orders(id),
    CONSTRAINT ck_sc_cash_cancel_assessment_amount CHECK (amount_paise > 0),
    CONSTRAINT ck_sc_cash_cancel_assessment_status CHECK (status IN ('ASSESSED', 'WAIVED'))
);

CREATE INDEX idx_sc_order_status_transition ON societycrave_orders(status, updated_at);
