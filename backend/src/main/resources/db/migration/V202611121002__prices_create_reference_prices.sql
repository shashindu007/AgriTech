-- Reference market prices (ER diagram, area 06; owned by the prices module, ATC-047 to 053).
--
-- A reference price is "a reference price, not an offer". Asking prices and buyer offers stay
-- in the marketplace tables, never here. Prices are never called live or real-time.
--
-- Release 1: an administrator types in or uploads a verified report (ATC-051). Each upload is
-- one price_imports row. Automatic HARTI import comes only after its reuse terms are confirmed.
-- price_alerts (ATC-052) is Release 2 and is not created yet.

-- Where prices come from. IDs are fixed so code and tests can rely on them.
CREATE TABLE price_sources
(
    id               SMALLINT     NOT NULL,
    code             VARCHAR(30)  NOT NULL,
    name             VARCHAR(150) NOT NULL,
    website_url      VARCHAR(255),
    update_frequency VARCHAR(10),
    terms_note       TEXT,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT price_sources_pk PRIMARY KEY (id),
    CONSTRAINT price_sources_code_uk UNIQUE (code),
    CONSTRAINT price_sources_update_frequency_check CHECK (update_frequency IN ('DAILY', 'WEEKLY', 'MONTHLY'))
);

INSERT INTO price_sources (id, code, name, website_url, update_frequency, terms_note)
VALUES (1, 'HARTI', 'Hector Kobbekaduwa Agrarian Research and Training Institute', 'https://www.harti.gov.lk',
        'DAILY', 'Reuse terms not confirmed yet. Until then, prices are entered from verified reports by an administrator.'),
       (2, 'ADMIN_MANUAL', 'Verified report entered by an administrator', NULL, NULL, NULL);

-- Places where prices are reported, for example an economic centre.
CREATE TABLE markets
(
    id          INTEGER GENERATED ALWAYS AS IDENTITY,
    name        VARCHAR(150) NOT NULL,
    district_id SMALLINT     NOT NULL,
    market_type VARCHAR(20)  NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT markets_pk PRIMARY KEY (id),
    CONSTRAINT markets_name_uk UNIQUE (name),
    CONSTRAINT markets_district_id_fk FOREIGN KEY (district_id) REFERENCES districts (id),
    CONSTRAINT markets_market_type_check CHECK (market_type IN ('ECONOMIC_CENTRE', 'WHOLESALE', 'RETAIL'))
);

-- One run of loading a price report. file_id and imported_by get their foreign keys when the
-- files and users tables exist.
CREATE TABLE price_imports
(
    id            BIGINT GENERATED ALWAYS AS IDENTITY,
    source_id     SMALLINT    NOT NULL,
    report_date   DATE        NOT NULL,
    method        VARCHAR(15) NOT NULL,
    file_id       BIGINT,
    status        VARCHAR(15) NOT NULL,
    rows_imported INTEGER     NOT NULL DEFAULT 0,
    rows_rejected INTEGER     NOT NULL DEFAULT 0,
    error_message TEXT,
    imported_by   BIGINT,
    started_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    finished_at   TIMESTAMPTZ,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT price_imports_pk PRIMARY KEY (id),
    CONSTRAINT price_imports_source_id_fk FOREIGN KEY (source_id) REFERENCES price_sources (id),
    CONSTRAINT price_imports_method_check CHECK (method IN ('AUTO', 'FILE_UPLOAD', 'MANUAL')),
    CONSTRAINT price_imports_status_check CHECK (status IN ('RUNNING', 'SUCCEEDED', 'PARTIAL', 'FAILED')),
    CONSTRAINT price_imports_rows_check CHECK (rows_imported >= 0 AND rows_rejected >= 0)
);

-- One reference price for one crop, market, price type and report date.
CREATE TABLE market_prices
(
    id            BIGINT GENERATED ALWAYS AS IDENTITY,
    crop_id       INTEGER        NOT NULL,
    variety_id    INTEGER,
    market_id     INTEGER        NOT NULL,
    source_id     SMALLINT       NOT NULL,
    import_id     BIGINT         NOT NULL,
    price_type    VARCHAR(15)    NOT NULL,
    unit_id       SMALLINT       NOT NULL,
    price_min_lkr NUMERIC(12, 2),
    price_max_lkr NUMERIC(12, 2),
    price_avg_lkr NUMERIC(12, 2),
    report_date   DATE           NOT NULL,
    created_at    TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT market_prices_pk PRIMARY KEY (id),
    -- Loading the same report twice adds nothing. NULLS NOT DISTINCT: a missing variety
    -- counts as the same value, so a row without a variety cannot be added twice either.
    CONSTRAINT market_prices_report_uk UNIQUE NULLS NOT DISTINCT
        (crop_id, variety_id, market_id, price_type, report_date, source_id),
    CONSTRAINT market_prices_crop_id_fk FOREIGN KEY (crop_id) REFERENCES crops (id),
    CONSTRAINT market_prices_variety_id_fk FOREIGN KEY (variety_id) REFERENCES crop_varieties (id),
    CONSTRAINT market_prices_market_id_fk FOREIGN KEY (market_id) REFERENCES markets (id),
    CONSTRAINT market_prices_source_id_fk FOREIGN KEY (source_id) REFERENCES price_sources (id),
    CONSTRAINT market_prices_import_id_fk FOREIGN KEY (import_id) REFERENCES price_imports (id),
    CONSTRAINT market_prices_unit_id_fk FOREIGN KEY (unit_id) REFERENCES units (id),
    CONSTRAINT market_prices_price_type_check CHECK (price_type IN ('WHOLESALE', 'RETAIL', 'PRODUCER')),
    CONSTRAINT market_prices_some_price_check
        CHECK (price_min_lkr IS NOT NULL OR price_max_lkr IS NOT NULL OR price_avg_lkr IS NOT NULL),
    CONSTRAINT market_prices_not_negative_check
        CHECK (price_min_lkr >= 0 AND price_max_lkr >= 0 AND price_avg_lkr >= 0),
    CONSTRAINT market_prices_min_max_check CHECK (price_min_lkr <= price_max_lkr)
);

-- The price list shows the newest reports first.
CREATE INDEX market_prices_report_date_idx ON market_prices (report_date DESC);
