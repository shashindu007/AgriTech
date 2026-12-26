-- What a user lets the people they trade with see (ATC-006, ER diagram area 01; owned by the
-- accounts module).
--
-- Private by default: a user without a row shares nothing, and every column starts false. Only
-- AccountsApi.findSharedContact reads this table for other modules, so the rule is in one place.
-- The exact place of a plot has its own switch (plots.share_exact_location, ATC-011).
CREATE TABLE privacy_settings
(
    user_id       BIGINT      NOT NULL,
    share_name    BOOLEAN     NOT NULL DEFAULT FALSE,
    share_phone   BOOLEAN     NOT NULL DEFAULT FALSE,
    share_email   BOOLEAN     NOT NULL DEFAULT FALSE,
    -- Farmers only: the village of the farmer profile (ATC-004)
    share_village BOOLEAN     NOT NULL DEFAULT FALSE,
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT privacy_settings_pk PRIMARY KEY (user_id),
    -- The settings mean nothing without their account
    CONSTRAINT privacy_settings_user_fk FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);
