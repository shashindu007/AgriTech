-- Crop list and crop varieties (ER diagram, area 03; owned by the crops module).
-- Reference prices (ATC-047) need them first. Crop cycles (ATC-016 onwards) and master
-- data (ATC-098) use the same tables.
--
-- No rows are added here: the real crop list comes with the master data work. Never invent
-- crops or prices (docs/rules/README.md).

CREATE TABLE crops
(
    id              INTEGER GENERATED ALWAYS AS IDENTITY,
    name_en         VARCHAR(100) NOT NULL,
    name_si         VARCHAR(100),
    name_ta         VARCHAR(100),
    category        VARCHAR(20)  NOT NULL,
    default_unit_id SMALLINT,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT crops_pk PRIMARY KEY (id),
    CONSTRAINT crops_name_en_uk UNIQUE (name_en),
    CONSTRAINT crops_category_check CHECK (category IN ('VEGETABLE', 'FRUIT', 'GRAIN', 'PULSE', 'SPICE', 'OTHER')),
    CONSTRAINT crops_default_unit_id_fk FOREIGN KEY (default_unit_id) REFERENCES units (id)
);

CREATE TABLE crop_varieties
(
    id         INTEGER GENERATED ALWAYS AS IDENTITY,
    crop_id    INTEGER      NOT NULL,
    name       VARCHAR(100) NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT crop_varieties_pk PRIMARY KEY (id),
    CONSTRAINT crop_varieties_crop_id_name_uk UNIQUE (crop_id, name),
    CONSTRAINT crop_varieties_crop_id_fk FOREIGN KEY (crop_id) REFERENCES crops (id)
);
