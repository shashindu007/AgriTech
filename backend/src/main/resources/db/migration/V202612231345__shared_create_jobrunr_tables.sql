-- The tables of JobRunr, the library that runs our background jobs. First used by ATC-034.
--
-- Copied from JobRunr 9.1.1 (org/jobrunr/storage/sql, common and postgres, v000 to v017, as one final
-- state). JobRunr does not create them itself (jobrunr.database.skip-create=true), because the
-- application user may not create tables. Only JobRunr reads and writes these tables.
--
-- When you update JobRunr: look for new files in that folder and add them as a new migration.
CREATE TABLE jobrunr_jobs
(
    id             NCHAR(36) PRIMARY KEY,
    version        INT          NOT NULL,
    jobAsJson      TEXT         NOT NULL,
    jobSignature   VARCHAR(512) NOT NULL,
    state          VARCHAR(36)  NOT NULL,
    createdAt      TIMESTAMP    NOT NULL,
    updatedAt      TIMESTAMP    NOT NULL,
    scheduledAt    TIMESTAMP,
    recurringJobId VARCHAR(128)
);

CREATE INDEX jobrunr_state_idx ON jobrunr_jobs (state);
CREATE INDEX jobrunr_job_signature_idx ON jobrunr_jobs (jobSignature);
CREATE INDEX jobrunr_job_created_at_idx ON jobrunr_jobs (createdAt);
CREATE INDEX jobrunr_job_scheduled_at_idx ON jobrunr_jobs (scheduledAt);
CREATE INDEX jobrunr_job_rci_idx ON jobrunr_jobs (recurringJobId);
CREATE INDEX jobrunr_jobs_state_updated_idx ON jobrunr_jobs (state ASC, updatedAt ASC);

CREATE TABLE jobrunr_recurring_jobs
(
    id        NCHAR(128) PRIMARY KEY,
    version   INT    NOT NULL,
    jobAsJson TEXT   NOT NULL,
    createdAt BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX jobrunr_recurring_job_created_at_idx ON jobrunr_recurring_jobs (createdAt);

CREATE TABLE jobrunr_backgroundjobservers
(
    id                         NCHAR(36) PRIMARY KEY,
    workerPoolSize             INT           NOT NULL,
    pollIntervalInSeconds      INT           NOT NULL,
    firstHeartbeat             TIMESTAMP(6)  NOT NULL,
    lastHeartbeat              TIMESTAMP(6)  NOT NULL,
    running                    INT           NOT NULL,
    systemTotalMemory          BIGINT        NOT NULL,
    systemFreeMemory           BIGINT        NOT NULL,
    systemCpuLoad              NUMERIC(3, 2) NOT NULL,
    processMaxMemory           BIGINT        NOT NULL,
    processFreeMemory          BIGINT        NOT NULL,
    processAllocatedMemory     BIGINT        NOT NULL,
    processCpuLoad             NUMERIC(3, 2) NOT NULL,
    deleteSucceededJobsAfter   VARCHAR(32),
    permanentlyDeleteJobsAfter VARCHAR(32),
    name                       VARCHAR(128)
);

CREATE INDEX jobrunr_bgjobsrvrs_fsthb_idx ON jobrunr_backgroundjobservers (firstHeartbeat);
CREATE INDEX jobrunr_bgjobsrvrs_lsthb_idx ON jobrunr_backgroundjobservers (lastHeartbeat);

CREATE TABLE jobrunr_metadata
(
    id        VARCHAR(156) PRIMARY KEY,
    name      VARCHAR(92) NOT NULL,
    owner     VARCHAR(64) NOT NULL,
    value     TEXT        NOT NULL,
    createdAt TIMESTAMP   NOT NULL,
    updatedAt TIMESTAMP   NOT NULL
);

INSERT INTO jobrunr_metadata (id, name, owner, value, createdAt, updatedAt)
VALUES ('succeeded-jobs-counter-cluster', 'succeeded-jobs-counter', 'cluster', '0', CURRENT_TIMESTAMP,
        CURRENT_TIMESTAMP);

CREATE VIEW jobrunr_jobs_stats AS
WITH job_stat_results AS (SELECT state, count(*) AS count FROM jobrunr_jobs GROUP BY state)
SELECT coalesce((SELECT sum(r.count) FROM job_stat_results r), 0)                              AS total,
       coalesce((SELECT sum(r.count) FROM job_stat_results r WHERE r.state = 'AWAITING'), 0)   AS awaiting,
       coalesce((SELECT sum(r.count) FROM job_stat_results r WHERE r.state = 'SCHEDULED'), 0)  AS scheduled,
       coalesce((SELECT sum(r.count) FROM job_stat_results r WHERE r.state = 'ENQUEUED'), 0)   AS enqueued,
       coalesce((SELECT sum(r.count) FROM job_stat_results r WHERE r.state = 'PROCESSING'), 0) AS processing,
       coalesce((SELECT sum(r.count) FROM job_stat_results r WHERE r.state = 'PROCESSED'), 0)  AS processed,
       coalesce((SELECT sum(r.count) FROM job_stat_results r WHERE r.state = 'FAILED'), 0)     AS failed,
       coalesce((SELECT sum(r.count) FROM job_stat_results r WHERE r.state = 'SUCCEEDED'), 0)  AS succeeded,
       coalesce((SELECT cast(cast(value AS CHAR(10)) AS DECIMAL(10, 0))
                 FROM jobrunr_metadata jm
                 WHERE jm.id = 'succeeded-jobs-counter-cluster'), 0)                           AS allTimeSucceeded,
       coalesce((SELECT sum(r.count) FROM job_stat_results r WHERE r.state = 'DELETED'), 0)    AS deleted,
       (SELECT count(*) FROM jobrunr_backgroundjobservers)                                     AS nbrOfBackgroundJobServers,
       (SELECT count(*) FROM jobrunr_recurring_jobs)                                           AS nbrOfRecurringJobs;
