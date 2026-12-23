-- Official severe-weather warnings (ATC-035; ER diagram, area 04; owned by the weather module).
--
-- The Department of Meteorology has no interface for programs, so an administrator types each
-- warning in from the official text (Architecture Design 12.1, row 3).
--
-- The ER diagram has one title and one message. Here each has a Sinhala and an English column,
-- because farmers must understand a warning in the language they use. Update the ER diagram.
--
-- A warning is shown from issued_at until just before valid_until. It is never deleted: ending
-- one early only moves valid_until to that moment.
CREATE TABLE weather_warnings
(
    id          BIGINT GENERATED ALWAYS AS IDENTITY,
    source      VARCHAR(30)  NOT NULL,
    severity    VARCHAR(10)  NOT NULL,
    title_en    VARCHAR(200) NOT NULL,
    title_si    VARCHAR(200) NOT NULL,
    message_en  TEXT         NOT NULL,
    message_si  TEXT         NOT NULL,
    source_url  VARCHAR(500),
    -- When the department issued it, not when we typed it in (that is created_at)
    issued_at   TIMESTAMPTZ  NOT NULL,
    valid_until TIMESTAMPTZ  NOT NULL,
    -- Goes up with every change, so a correction made from an old form is refused
    version     INTEGER      NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT weather_warnings_pk PRIMARY KEY (id),
    -- "Warnings are shown only when received from a supported official source"
    CONSTRAINT weather_warnings_source_check CHECK (source IN ('DEPT_OF_METEOROLOGY')),
    CONSTRAINT weather_warnings_severity_check CHECK (severity IN ('ADVISORY', 'WATCH', 'WARNING')),
    CONSTRAINT weather_warnings_source_url_check CHECK (source_url ~ '^https?://\S+$'),
    -- Equal when a warning is ended in the same second it was issued
    CONSTRAINT weather_warnings_period_check CHECK (valid_until >= issued_at)
);

-- Farmers only ask for warnings that are not over yet
CREATE INDEX weather_warnings_valid_until_idx ON weather_warnings (valid_until);

-- The districts each warning covers
CREATE TABLE weather_warning_districts
(
    warning_id  BIGINT   NOT NULL,
    district_id SMALLINT NOT NULL,
    CONSTRAINT weather_warning_districts_pk PRIMARY KEY (warning_id, district_id),
    CONSTRAINT weather_warning_districts_warning_fk
        FOREIGN KEY (warning_id) REFERENCES weather_warnings (id) ON DELETE CASCADE,
    CONSTRAINT weather_warning_districts_district_fk FOREIGN KEY (district_id) REFERENCES districts (id)
);

CREATE INDEX weather_warning_districts_district_idx ON weather_warning_districts (district_id);
