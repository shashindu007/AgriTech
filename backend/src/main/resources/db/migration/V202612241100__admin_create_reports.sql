-- Reports of users about a listing or another user (ATC-062; ER diagram, area 09; owned by the admin
-- module). Administrators handle them with ATC-092, which fills handled_by, resolution and resolved_at.
CREATE TABLE reports
(
    id          BIGINT GENERATED ALWAYS AS IDENTITY,
    reporter_id BIGINT      NOT NULL,
    target_type VARCHAR(20) NOT NULL,
    -- No foreign key: it points to a different table for each target_type
    target_id   BIGINT      NOT NULL,
    -- The listing where a seller was reported, so an administrator knows what the report is about
    listing_id  BIGINT,
    reason      VARCHAR(20) NOT NULL,
    details     TEXT,
    status      VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    handled_by  BIGINT,
    resolution  TEXT,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    resolved_at TIMESTAMPTZ,
    CONSTRAINT reports_pk PRIMARY KEY (id),
    CONSTRAINT reports_reporter_fk FOREIGN KEY (reporter_id) REFERENCES users (id),
    CONSTRAINT reports_handled_by_fk FOREIGN KEY (handled_by) REFERENCES users (id),
    CONSTRAINT reports_listing_fk FOREIGN KEY (listing_id) REFERENCES produce_listings (id),
    CONSTRAINT reports_listing_check CHECK (listing_id IS NULL OR target_type = 'USER'),
    CONSTRAINT reports_target_check CHECK (target_type IN ('USER', 'LISTING', 'OFFER', 'PRODUCT', 'ARTICLE')),
    CONSTRAINT reports_reason_check CHECK (reason IN
        ('FAKE', 'MISLEADING', 'ABUSE', 'QUALITY_DISPUTE', 'OTHER')),
    CONSTRAINT reports_details_check CHECK (reason <> 'OTHER' OR details IS NOT NULL),
    CONSTRAINT reports_status_check CHECK (status IN ('OPEN', 'IN_REVIEW', 'RESOLVED', 'DISMISSED'))
);

-- One user has one open report about the same thing. After it is handled, a new one is possible.
-- A seller can be reported once for each listing. NULLS NOT DISTINCT: a report without a listing_id
-- also counts as the same one.
CREATE UNIQUE INDEX reports_one_open_uk ON reports (reporter_id, target_type, target_id, listing_id)
    NULLS NOT DISTINCT
    WHERE status IN ('OPEN', 'IN_REVIEW');
-- The queue of administrators (ATC-092)
CREATE INDEX reports_status_idx ON reports (status, created_at);
