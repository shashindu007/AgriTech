-- Audit history (ATC-097, ER diagram area 09; owned by shared). Insert-only: nobody can change or
-- remove a row through the application.

CREATE TABLE audit_logs
(
    id          BIGINT GENERATED ALWAYS AS IDENTITY,
    -- No foreign key on purpose: the history stays when an account is deleted. NULL = the system.
    actor_id    BIGINT,
    action      VARCHAR(60) NOT NULL,
    -- The table and row that changed, also when the row does not exist any more
    entity      VARCHAR(60) NOT NULL,
    entity_id   BIGINT      NOT NULL,
    reason      TEXT,
    before_data JSONB,
    after_data  JSONB,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT audit_logs_pk PRIMARY KEY (id)
);

-- The history of one record, of one person, of one kind of change and of a period (ATC-097 part 3)
CREATE INDEX audit_logs_entity_idx ON audit_logs (entity, entity_id, id DESC);
CREATE INDEX audit_logs_actor_idx ON audit_logs (actor_id, id DESC);
CREATE INDEX audit_logs_action_idx ON audit_logs (action, id DESC);
CREATE INDEX audit_logs_created_idx ON audit_logs (created_at);

-- New tables let the application change and delete rows (infra/docker/postgres/init). Not this one.
REVOKE UPDATE, DELETE, TRUNCATE ON audit_logs FROM agritech_app;
