-- 1 acre is exactly 160 perches (ATC-013). The factor was rounded to 25.29 sq m, which gives 160.018.
-- 4,046.86 / 160 = 25.292875.
UPDATE units
SET to_base_factor = 25.292875,
    updated_at     = now()
WHERE code = 'PERCH';

-- The area in square metres of plots entered in perches follows the factor. What the farmer entered
-- stays the same. An area calculated from a length and a width does not depend on the factor.
UPDATE plots
SET area_sq_m = round(area_value * 25.292875, 2)
WHERE area_unit_id = (SELECT id FROM units WHERE code = 'PERCH')
  AND area_method = 'ENTERED';
