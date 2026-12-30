-- Notifications by email (ATC-087; owned by the notifications module).

-- Email is off until the user switches it on, also for news that is always on in the app.
ALTER TABLE notification_preferences
    ADD COLUMN email_enabled BOOLEAN NOT NULL DEFAULT false;

-- What has to leave the app, and what happened to it. The row is saved together with the
-- notification, so a crash can never lose an email. A job sends the rows that are due.
CREATE TABLE notification_deliveries
(
    id              BIGINT GENERATED ALWAYS AS IDENTITY,
    notification_id BIGINT      NOT NULL,
    channel         VARCHAR(20) NOT NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'WAITING',
    attempts        SMALLINT    NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_attempt_at TIMESTAMPTZ,
    -- The kind of problem, for example MailSendException. Never the address or the text
    last_error      VARCHAR(100),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT notification_deliveries_pk PRIMARY KEY (id),
    CONSTRAINT notification_deliveries_notification_fk FOREIGN KEY (notification_id)
        REFERENCES notifications (id) ON DELETE CASCADE,
    CONSTRAINT notification_deliveries_once_uk UNIQUE (notification_id, channel),
    CONSTRAINT notification_deliveries_channel_check CHECK (channel IN ('EMAIL')),
    CONSTRAINT notification_deliveries_status_check CHECK (status IN ('WAITING', 'SENT', 'FAILED', 'SKIPPED')),
    CONSTRAINT notification_deliveries_attempts_check CHECK (attempts >= 0)
);

-- The job asks for the due rows every minute; almost all rows are finished
CREATE INDEX notification_deliveries_due_idx ON notification_deliveries (next_attempt_at) WHERE status = 'WAITING';

-- The code in the unsubscribe link of each email. It is saved as it is and not as a hash, because
-- every email needs it again. All it can do is switch emails off.
CREATE TABLE email_unsubscribe_codes
(
    user_id    BIGINT      NOT NULL,
    code       VARCHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT email_unsubscribe_codes_pk PRIMARY KEY (user_id),
    CONSTRAINT email_unsubscribe_codes_code_uk UNIQUE (code),
    CONSTRAINT email_unsubscribe_codes_user_fk FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);
