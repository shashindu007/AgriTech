-- Which notifications a user wants (ATC-086, ER diagram area 09; owned by the notifications module).
-- Only choices are saved: a type without a row is on, so a new user and a new type need nothing here.
-- Release 2 adds email_enabled and push_enabled together with these ways of sending.

CREATE TABLE notification_preferences
(
    user_id        BIGINT      NOT NULL,
    type           VARCHAR(40) NOT NULL,
    in_app_enabled BOOLEAN     NOT NULL,
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT notification_preferences_pk PRIMARY KEY (user_id, type),
    CONSTRAINT notification_preferences_user_fk FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);
