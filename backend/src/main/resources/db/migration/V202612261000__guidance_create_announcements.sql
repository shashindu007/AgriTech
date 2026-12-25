-- Official announcements (ATC-095; ER diagram, area 05; owned by the guidance module).
--
-- Different from the ER diagram, so update it: title and text in Sinhala and English (users must
-- understand them), several districts, whole days, and the role as text.
--
-- An announcement is shown from starts_on to the end of ends_on, in Sri Lanka time. It is never deleted:
-- ending it early sets ended_at, so we always know what users saw.
CREATE TABLE announcements
(
    id            BIGINT GENERATED ALWAYS AS IDENTITY,
    author_id     BIGINT       NOT NULL,
    title_en      VARCHAR(200) NOT NULL,
    title_si      VARCHAR(200) NOT NULL,
    text_en       TEXT         NOT NULL,
    text_si       TEXT         NOT NULL,
    -- Empty: every role
    audience_role VARCHAR(20),
    starts_on     DATE         NOT NULL,
    ends_on       DATE         NOT NULL,
    ended_at      TIMESTAMPTZ,
    -- Goes up with every change, so a correction made from an old form is refused
    version       INTEGER      NOT NULL DEFAULT 0,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT announcements_pk PRIMARY KEY (id),
    CONSTRAINT announcements_author_fk FOREIGN KEY (author_id) REFERENCES users (id),
    CONSTRAINT announcements_role_check CHECK (audience_role IN ('FARMER', 'BUYER', 'DEALER', 'OFFICER')),
    CONSTRAINT announcements_days_check CHECK (ends_on >= starts_on)
);

-- Users only ask for announcements that are not over
CREATE INDEX announcements_ends_on_idx ON announcements (ends_on) WHERE ended_at IS NULL;

-- The districts an announcement is for. No rows: every district.
CREATE TABLE announcement_districts
(
    announcement_id BIGINT   NOT NULL,
    district_id     SMALLINT NOT NULL,
    CONSTRAINT announcement_districts_pk PRIMARY KEY (announcement_id, district_id),
    CONSTRAINT announcement_districts_announcement_fk
        FOREIGN KEY (announcement_id) REFERENCES announcements (id) ON DELETE CASCADE,
    CONSTRAINT announcement_districts_district_fk FOREIGN KEY (district_id) REFERENCES districts (id)
);
