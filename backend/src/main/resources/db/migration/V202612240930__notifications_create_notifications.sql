-- Notification centre (ATC-085, ER diagram area 08; owned by the notifications module).
-- The text is not saved: the website builds it from the type and params, in the user's language.

CREATE TABLE notifications
(
    id         BIGINT GENERATED ALWAYS AS IDENTITY,
    user_id    BIGINT       NOT NULL,
    type       VARCHAR(40)  NOT NULL,
    params     JSONB        NOT NULL DEFAULT '{}',
    -- The page of the website with the related record, for example /farm/reminders
    link       VARCHAR(200) NOT NULL,
    -- What happened, so the same thing is never told twice, for example after a job runs again
    event_key  VARCHAR(120) NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    read_at    TIMESTAMPTZ,
    CONSTRAINT notifications_pk PRIMARY KEY (id),
    CONSTRAINT notifications_user_fk FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT notifications_event_uk UNIQUE (user_id, event_key),
    -- Only pages of our own website
    CONSTRAINT notifications_link_check CHECK (link ~ '^/([^/\\]|$)')
);

-- The list, newest first, and the unread count in the header
CREATE INDEX notifications_user_idx ON notifications (user_id, id DESC);
CREATE INDEX notifications_unread_idx ON notifications (user_id) WHERE read_at IS NULL;
