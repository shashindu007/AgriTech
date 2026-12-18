-- Master lists (ATC-098): an administrator can deactivate a district or a unit.
-- A deactivated item is not offered in new forms, but old records still point to it and still
-- show its name ("Deactivated items stay on old records"). Rows are never deleted.
--
-- is_active is not in the ER diagram: the team agreed to add it for ATC-098 (Dec 2026).
ALTER TABLE districts
    ADD COLUMN is_active BOOLEAN NOT NULL DEFAULT true;

ALTER TABLE units
    ADD COLUMN is_active BOOLEAN NOT NULL DEFAULT true;
