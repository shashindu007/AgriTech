-- How the area of a plot was found (ATC-012): entered by the farmer, or calculated from a length and
-- a width. The length and width are kept as entered. Plots saved before this were all entered.
ALTER TABLE plots
    ADD COLUMN area_method  VARCHAR(20) NOT NULL DEFAULT 'ENTERED',
    ADD COLUMN length_value NUMERIC(8, 3),
    ADD COLUMN width_value  NUMERIC(8, 3),
    ADD COLUMN length_unit  VARCHAR(10),
    ADD CONSTRAINT plots_area_method_check CHECK (area_method IN ('ENTERED', 'LENGTH_WIDTH')),
    ADD CONSTRAINT plots_length_unit_check CHECK (length_unit IN ('METRE', 'FOOT')),
    ADD CONSTRAINT plots_measurements_check CHECK (
        CASE area_method
            WHEN 'LENGTH_WIDTH' THEN length_value IS NOT NULL AND length_value > 0
                AND width_value IS NOT NULL AND width_value > 0 AND length_unit IS NOT NULL
            ELSE length_value IS NULL AND width_value IS NULL AND length_unit IS NULL
        END);
