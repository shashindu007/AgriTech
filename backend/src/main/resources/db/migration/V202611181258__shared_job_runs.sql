-- job_runs (shared module, ER area 09): one row per run of a background or scheduled job.
-- First writer: the nightly database backup (infra/scripts/backup.sh, ATC-106), which connects as
-- agritech_app. Monitoring reads it to alert on failed or missing backups (docs/runbook/backup-restore.md).
-- Columns, status values and job names (upper case, e.g. DB_BACKUP) follow the ER diagram.

CREATE TABLE job_runs
(
    id            BIGINT GENERATED ALWAYS AS IDENTITY,
    job_name      TEXT                     NOT NULL,
    status        TEXT                     NOT NULL DEFAULT 'RUNNING',
    started_at    TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    finished_at   TIMESTAMP WITH TIME ZONE,
    details       JSONB,
    error_message TEXT,
    CONSTRAINT job_runs_pk PRIMARY KEY (id),
    CONSTRAINT job_runs_status_check CHECK (status IN ('RUNNING', 'SUCCEEDED', 'FAILED')),
    -- A finished run has an end time, a running one has not
    CONSTRAINT job_runs_finished_at_check CHECK ((status = 'RUNNING') = (finished_at IS NULL))
);

-- "Latest run of job X" (monitoring, admin screens)
CREATE INDEX job_runs_job_name_started_at_idx ON job_runs (job_name, started_at DESC);
