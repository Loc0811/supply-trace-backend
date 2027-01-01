CREATE TABLE account_tokens (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    purpose varchar(30) NOT NULL CHECK (purpose IN ('EMAIL_VERIFICATION','PASSWORD_RESET')),
    token_hash varchar(128) NOT NULL UNIQUE,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at timestamptz NOT NULL,
    used_at timestamptz,
    CHECK (expires_at > created_at)
);
CREATE INDEX account_tokens_ix_user_purpose ON account_tokens (user_id, purpose);
CREATE INDEX account_tokens_ix_expires_at ON account_tokens (expires_at);

CREATE TABLE ownership_transfer_requests (
    id uuid PRIMARY KEY,
    company_id uuid NOT NULL REFERENCES companies(id) ON DELETE RESTRICT,
    from_user_id uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    to_user_id uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    status varchar(20) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING','ACCEPTED','REJECTED','CANCELLED','EXPIRED')),
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at timestamptz NOT NULL,
    resolved_at timestamptz,
    CHECK (from_user_id <> to_user_id),
    CHECK (expires_at > created_at)
);
CREATE UNIQUE INDEX ownership_transfer_requests_uq_pending_company
    ON ownership_transfer_requests (company_id) WHERE status = 'PENDING';
