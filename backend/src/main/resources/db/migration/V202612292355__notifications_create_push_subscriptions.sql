-- The browsers that a user allowed to show notifications (ATC-088; owned by the notifications module).
-- The browser makes these values. To send with them, our private key is needed too. That key is never
-- in the database.
CREATE TABLE push_subscriptions
(
    id         BIGINT GENERATED ALWAYS AS IDENTITY,
    user_id    BIGINT        NOT NULL,
    -- An address at the push service of the browser, for example of Google or Mozilla
    endpoint   VARCHAR(2000) NOT NULL,
    -- The public key and the secret of the browser, to encrypt the message for it (base64url)
    p256dh     VARCHAR(100)  NOT NULL,
    auth       VARCHAR(50)   NOT NULL,
    created_at TIMESTAMPTZ   NOT NULL DEFAULT now(),
    -- The last time the browser sent it again; the oldest goes first when there are too many
    updated_at TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT push_subscriptions_pk PRIMARY KEY (id),
    -- One browser belongs to one user: the last one who switched it on there
    CONSTRAINT push_subscriptions_endpoint_uk UNIQUE (endpoint),
    CONSTRAINT push_subscriptions_user_fk FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT push_subscriptions_endpoint_check CHECK (endpoint LIKE 'https://%')
);

CREATE INDEX push_subscriptions_user_idx ON push_subscriptions (user_id, updated_at DESC);
