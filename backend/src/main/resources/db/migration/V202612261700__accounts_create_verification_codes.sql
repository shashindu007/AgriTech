-- One-time codes sent to a user's email (ATC-003, ER diagram area 01; owned by the accounts module).
--
-- A password reset link carries a random code. Only the SHA-256 hash of the code is stored, so a
-- copy of this table cannot be used to change anybody's password. A code works once (used_at) and
-- only until expires_at. Rows older than a day are removed when the same user asks again.
CREATE TABLE verification_codes
(
    id         BIGINT GENERATED ALWAYS AS IDENTITY,
    user_id    BIGINT      NOT NULL,
    -- Only PASSWORD_RESET for now; an email check can use the same table later
    purpose    VARCHAR(20) NOT NULL,
    code_hash  VARCHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    used_at    TIMESTAMPTZ,
    CONSTRAINT verification_codes_pk PRIMARY KEY (id),
    CONSTRAINT verification_codes_code_hash_uk UNIQUE (code_hash),
    -- A code means nothing without its account
    CONSTRAINT verification_codes_user_fk FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT verification_codes_purpose_check CHECK (purpose IN ('PASSWORD_RESET')),
    CONSTRAINT verification_codes_expires_check CHECK (expires_at > created_at)
);

-- For counting the links of the last hour and removing the old ones.
CREATE INDEX verification_codes_user_idx ON verification_codes (user_id, purpose, created_at);
