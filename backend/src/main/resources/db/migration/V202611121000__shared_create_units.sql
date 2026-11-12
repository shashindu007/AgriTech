-- Units of measure (ER diagram, units table; owned by the shared module).
-- Every column named ..._unit_id in any module points here: plot areas, harvest weights,
-- reference prices (ATC-047) and so on.
--
-- IDs are fixed (1-9), so a unit has the same ID on every database.
-- to_base_factor converts to the base unit of its kind: square metre for AREA, kilogram for
-- WEIGHT, litre for VOLUME and one piece for COUNT (1 acre = 4,046.86 sq m, 1 perch = 25.29 sq m).
--
-- name_ta stays NULL until the Tamil names are checked, the same as districts.

CREATE TABLE units
(
    id             SMALLINT       NOT NULL,
    code           VARCHAR(20)    NOT NULL,
    kind           VARCHAR(20)    NOT NULL,
    to_base_factor NUMERIC(14, 6) NOT NULL,
    name_en        VARCHAR(50)    NOT NULL,
    name_si        VARCHAR(50)    NOT NULL,
    name_ta        VARCHAR(50),
    created_at     TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT units_pk PRIMARY KEY (id),
    CONSTRAINT units_code_uk UNIQUE (code),
    CONSTRAINT units_kind_check CHECK (kind IN ('AREA', 'WEIGHT', 'VOLUME', 'COUNT')),
    CONSTRAINT units_to_base_factor_check CHECK (to_base_factor > 0)
);

INSERT INTO units (id, code, kind, to_base_factor, name_en, name_si)
VALUES (1, 'ACRE', 'AREA', 4046.86, 'Acre', 'අක්කර'),
       (2, 'HECTARE', 'AREA', 10000, 'Hectare', 'හෙක්ටයාර'),
       (3, 'PERCH', 'AREA', 25.29, 'Perch', 'පර්චස්'),
       (4, 'SQ_M', 'AREA', 1, 'Square metre', 'වර්ග මීටර'),
       (5, 'KG', 'WEIGHT', 1, 'Kilogram', 'කිලෝග්‍රෑම්'),
       (6, 'G', 'WEIGHT', 0.001, 'Gram', 'ග්‍රෑම්'),
       (7, 'TONNE', 'WEIGHT', 1000, 'Tonne', 'ටොන්'),
       (8, 'L', 'VOLUME', 1, 'Litre', 'ලීටර'),
       (9, 'PIECE', 'COUNT', 1, 'Piece', 'කෑලි');
