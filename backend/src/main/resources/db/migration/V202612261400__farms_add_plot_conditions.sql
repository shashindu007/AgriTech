-- Soil, irrigation and water source of a plot (ATC-014, ER diagram area 02; owned by the farms
-- module).
--
-- Each one is optional: NULL means the farmer did not say. The codes are fixed lists; the website
-- shows a name in the farmer's language for each. A new code needs a new migration that changes
-- the check.
ALTER TABLE plots
    ADD COLUMN soil_type    VARCHAR(20),
    ADD COLUMN irrigation   VARCHAR(20),
    ADD COLUMN water_source VARCHAR(20),
    ADD CONSTRAINT plots_soil_type_check
        CHECK (soil_type IN ('SANDY', 'LOAMY', 'CLAY', 'RED_EARTH', 'ALLUVIAL', 'PEATY', 'OTHER')),
    ADD CONSTRAINT plots_irrigation_check
        CHECK (irrigation IN ('RAIN_FED', 'FLOOD', 'SPRINKLER', 'DRIP', 'BY_HAND', 'OTHER')),
    ADD CONSTRAINT plots_water_source_check
        CHECK (water_source IN ('RAIN', 'TANK', 'CANAL', 'RIVER', 'WELL', 'TUBE_WELL', 'PIPE', 'OTHER'));
