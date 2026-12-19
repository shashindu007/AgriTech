-- Master lists (ATC-098): an administrator can deactivate a crop or a variety, and variety names
-- can be translated into Sinhala (and Tamil in Release 2).
--
-- crop_varieties.name stays the English name (ER diagram); name_si and name_ta are new.
-- They may be empty: many variety names (for example "Bg 360") are the same in every language.
--
-- is_active, name_si and name_ta on crop_varieties are not in the ER diagram: the team agreed to
-- add them for ATC-098 (Dec 2026).
ALTER TABLE crops
    ADD COLUMN is_active BOOLEAN NOT NULL DEFAULT true;

ALTER TABLE crop_varieties
    ADD COLUMN name_si   VARCHAR(100),
    ADD COLUMN name_ta   VARCHAR(100),
    ADD COLUMN is_active BOOLEAN NOT NULL DEFAULT true;
