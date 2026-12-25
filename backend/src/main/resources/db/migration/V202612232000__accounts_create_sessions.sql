-- Signed-in sessions (ATC-002, ER diagram area 01; owned by the accounts module).
--
-- The website keeps a refresh token in an HttpOnly cookie. Only the SHA-256 hash of the token is
-- stored here, so a copy of this table cannot be used to sign in.
--
-- One row per refresh token. Each refresh replaces the token: the old row gets replaced_at and a new
-- row is added with the same family_id. All rows of one family belong to one sign-in on one device.
-- A replaced token that comes back later was copied, so all sessions of that user are ended.
CREATE TABLE sessions
(
    id                BIGINT GENERATED ALWAYS AS IDENTITY,
    user_id           BIGINT      NOT NULL,
    family_id         UUID        NOT NULL,
    token_hash        VARCHAR(64) NOT NULL,
    created_at        TIMESTAMPTZ NOT NULL,
    -- The end of this token when it is not used (a session without use expires)
    expires_at        TIMESTAMPTZ NOT NULL,
    -- The end of the whole session, however often it is used
    family_expires_at TIMESTAMPTZ NOT NULL,
    replaced_at       TIMESTAMPTZ,
    ended_at          TIMESTAMPTZ,
    CONSTRAINT sessions_pk PRIMARY KEY (id),
    CONSTRAINT sessions_token_hash_uk UNIQUE (token_hash),
    CONSTRAINT sessions_user_fk FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT sessions_expires_check CHECK (expires_at <= family_expires_at)
);

-- For ending all sessions of a user and removing the expired ones.
CREATE INDEX sessions_user_idx ON sessions (user_id);

ALTER TABLE users ADD COLUMN last_login_at TIMESTAMPTZ;
