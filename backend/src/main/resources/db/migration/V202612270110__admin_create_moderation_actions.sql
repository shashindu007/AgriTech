-- What administrators decided about reported listings and users (ATC-092; ER diagram, area 09; owned by
-- the admin module). DISMISS is not in the ER diagram: with it, every decision about a report has a row.
CREATE TABLE moderation_actions
(
    id          BIGINT GENERATED ALWAYS AS IDENTITY,
    admin_id    BIGINT      NOT NULL,
    action      VARCHAR(20) NOT NULL,
    target_type VARCHAR(20) NOT NULL,
    -- No foreign key: it points to a different table for each target_type
    target_id   BIGINT      NOT NULL,
    reason      TEXT        NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT moderation_actions_pk PRIMARY KEY (id),
    CONSTRAINT moderation_actions_admin_fk FOREIGN KEY (admin_id) REFERENCES users (id),
    CONSTRAINT moderation_actions_action_check CHECK (action IN
        ('DISMISS', 'WARN', 'HIDE', 'REMOVE', 'SUSPEND_USER', 'RESTORE')),
    CONSTRAINT moderation_actions_target_check CHECK (target_type IN
        ('USER', 'LISTING', 'OFFER', 'PRODUCT', 'ARTICLE'))
);

-- How often a user was warned, and why an account is suspended
CREATE INDEX moderation_actions_target_idx ON moderation_actions (target_type, target_id, action);

-- One decision can close many reports, so the report points to the decision and not the other way round.
ALTER TABLE reports
    ADD COLUMN action_id BIGINT,
    ADD CONSTRAINT reports_action_fk FOREIGN KEY (action_id) REFERENCES moderation_actions (id);

CREATE INDEX reports_action_idx ON reports (action_id);
CREATE INDEX reports_target_idx ON reports (target_type, target_id, id);
