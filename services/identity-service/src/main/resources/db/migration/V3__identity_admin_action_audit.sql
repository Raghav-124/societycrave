CREATE TABLE societycrave_identity_admin_audit (
    id uuid PRIMARY KEY,
    actor_user_id uuid NOT NULL REFERENCES societycrave_users (id),
    action varchar(64) NOT NULL,
    target_type varchar(64) NOT NULL,
    target_id varchar(64) NOT NULL,
    detail varchar(1000) NOT NULL,
    created_at timestamp with time zone NOT NULL
);

CREATE INDEX idx_sc_identity_admin_audit_created
    ON societycrave_identity_admin_audit (created_at DESC);
