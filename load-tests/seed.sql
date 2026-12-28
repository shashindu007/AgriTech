-- Made-up data for the load test (docs/performance.md). Every person, price and quantity is invented.
--
-- Only for the empty, throw-away database of infra/docker/compose.load.yaml. It stops when there is
-- already a user, so it can never fill a database that somebody uses.
--
--   psql -v ON_ERROR_STOP=1 -v password='...' -f seed.sql
\set ON_ERROR_STOP on
SET search_path = agritech, public;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM users) THEN
        RAISE EXCEPTION 'This database already has users. The load test needs an empty one.';
    END IF;
END
$$;

CREATE EXTENSION IF NOT EXISTS pgcrypto SCHEMA public;

BEGIN;
-- The same "random" numbers in every run, so two results can be compared
SELECT setseed(0.42);

-- --- People: 500 farmers, 200 buyers, 1 administrator ----------------------------------------
-- All with the same password, so one hash is enough
CREATE TEMP TABLE people AS
SELECT kind, n, 'load-' || kind || '-' || n || '@example.com' AS email
FROM (SELECT 'farmer' AS kind, n FROM generate_series(1, 500) n
      UNION ALL SELECT 'buyer', n FROM generate_series(1, 200) n
      UNION ALL SELECT 'admin', 1) made_up;

INSERT INTO users (full_name, email, password_hash, preferred_language)
SELECT 'Test ' || kind || ' ' || n, email, hash, CASE WHEN n % 2 = 0 THEN 'SI' ELSE 'EN' END
FROM people, (SELECT crypt(:'password', gen_salt('bf', 10)) AS hash) once
ORDER BY kind, n;

ALTER TABLE people ADD COLUMN user_id BIGINT;
UPDATE people SET user_id = users.id FROM users WHERE users.email = people.email;

INSERT INTO user_roles (user_id, role_id)
SELECT user_id, roles.id FROM people JOIN roles ON roles.code = upper(kind);
INSERT INTO farmer_profiles (user_id, district_id)
SELECT user_id, 1 + n % 25 FROM people WHERE kind = 'farmer';
INSERT INTO buyer_profiles (user_id, district_id)
SELECT user_id, 1 + n % 25 FROM people WHERE kind = 'buyer';

-- --- Crops and markets ------------------------------------------------------------------------
INSERT INTO crops (name_en, name_si, category)
VALUES ('Beans', 'බෝංචි', 'VEGETABLE'), ('Carrot', 'කැරට්', 'VEGETABLE'), ('Cabbage', 'ගෝවා', 'VEGETABLE'),
       ('Tomato', 'තක්කාලි', 'VEGETABLE'), ('Brinjal', 'වම්බටු', 'VEGETABLE'), ('Pumpkin', 'වට්ටක්කා', 'VEGETABLE'),
       ('Leeks', 'ලීක්ස්', 'VEGETABLE'), ('Beetroot', 'බීට්රූට්', 'VEGETABLE'), ('Radish', 'රාබු', 'VEGETABLE'),
       ('Cucumber', 'පිපිඤ්ඤා', 'VEGETABLE'), ('Okra', 'බණ්ඩක්කා', 'VEGETABLE'), ('Capsicum', 'මාළු මිරිස්', 'VEGETABLE'),
       ('Potato', 'අර්තාපල්', 'VEGETABLE'), ('Snake gourd', 'පතෝල', 'VEGETABLE'), ('Bitter gourd', 'කරවිල', 'VEGETABLE'),
       ('Banana', 'කෙසෙල්', 'FRUIT'), ('Papaya', 'පැපොල්', 'FRUIT'), ('Mango', 'අඹ', 'FRUIT'),
       ('Pineapple', 'අන්නාසි', 'FRUIT'), ('Paddy', 'වී', 'GRAIN'), ('Maize', 'බඩ ඉරිඟු', 'GRAIN'),
       ('Green gram', 'මුං ඇට', 'PULSE'), ('Chilli', 'මිරිස්', 'SPICE'), ('Ginger', 'ඉඟුරු', 'SPICE');
INSERT INTO crop_varieties (crop_id, name)
SELECT id, 'Test variety ' || v FROM crops, generate_series(1, 3) v;
INSERT INTO markets (name, district_id, market_type)
SELECT 'Test market ' || n, 1 + n % 25, 'WHOLESALE' FROM generate_series(1, 20) n;

-- --- Farms: 1 farm with 2 plots for each farmer, 5 crops on each plot (1 still grows) ---------
INSERT INTO farms (farmer_id, name, district_id)
SELECT user_id, 'Test farm', 1 + n % 25 FROM people WHERE kind = 'farmer';
INSERT INTO plots (farm_id, name, area_value, area_unit_id, area_sq_m)
SELECT farms.id, 'Plot ' || p, 1, units.id, 4046.86
FROM farms, generate_series(1, 2) p, units WHERE units.code = 'ACRE';

CREATE TEMP TABLE crop_ids AS
SELECT row_number() OVER (ORDER BY id) - 1 AS n, id FROM crops;
INSERT INTO crop_cycles (plot_id, crop_id, planting_date, expected_harvest_date, planned_quantity,
                         planned_unit_id, current_stage, status)
SELECT plots.id, crop_ids.id, current_date - 60 - 120 * age, current_date + 30 - 120 * age, 500, units.id,
       CASE WHEN age = 0 THEN 'GROWING' ELSE 'COMPLETED' END, CASE WHEN age = 0 THEN 'ACTIVE' ELSE 'COMPLETED' END
FROM plots
    CROSS JOIN generate_series(0, 4) age
    JOIN crop_ids ON crop_ids.n = (plots.id * 7 + age) % 24
    JOIN units ON units.code = 'KG';

CREATE TEMP TABLE cycles AS
SELECT c.id, c.crop_id, c.plot_id, c.status, c.planting_date, c.expected_harvest_date, f.farmer_id, f.district_id
FROM crop_cycles c JOIN plots p ON p.id = c.plot_id JOIN farms f ON f.id = p.farm_id;

INSERT INTO crop_stage_changes (crop_cycle_id, stage, changed_at, changed_by)
SELECT id, stage, planting_date + days, farmer_id
FROM cycles, (VALUES ('LAND_PREP', -7), ('PLANTING', 0), ('GROWING', 14)) stages (stage, days);
INSERT INTO farm_activities (crop_cycle_id, activity_type, activity_date)
SELECT id, CASE WHEN w % 3 = 0 THEN 'WEEDING' ELSE 'WATERING' END, planting_date + 5 * w
FROM cycles, generate_series(1, 10) w;
INSERT INTO expenses (crop_cycle_id, category, amount_lkr, expense_date)
SELECT id, CASE WHEN e % 2 = 0 THEN 'LABOUR' ELSE 'SEED' END, 1000, planting_date + 10 * e
FROM cycles, generate_series(1, 5) e;
INSERT INTO harvests (crop_cycle_id, harvest_date, quantity, unit_id, quantity_kg, grade_id, quantity_committed)
SELECT cycles.id, expected_harvest_date, 400, units.id, 400, grades.id, 300
FROM cycles
    JOIN units ON units.code = 'KG'
    JOIN quality_grades grades ON grades.crop_id IS NULL AND grades.code = 'A'
WHERE status = 'COMPLETED';

-- --- For sale: 5,000 active listings (4,000 harvested, 1,000 planned) and 2,000 closed ones -----
INSERT INTO produce_listings (farmer_id, listing_kind, harvest_id, crop_cycle_id, crop_id, variety_id, grade_id,
                              quantity_total, quantity_available, unit_id, ready_date, district_id, status,
                              asking_price_per_unit, created_at)
SELECT cycles.farmer_id, CASE WHEN h.id IS NULL THEN 'PLANNED' ELSE 'HARVESTED' END, h.id, cycles.id, cycles.crop_id,
       (SELECT v.id FROM crop_varieties v WHERE v.crop_id = cycles.crop_id ORDER BY v.id OFFSET cycles.id % 3 LIMIT 1),
       h.grade_id, 300, 300, units.id, expected_harvest_date, cycles.district_id, 'ACTIVE', 100,
       now() - random() * interval '60 days'
FROM cycles JOIN units ON units.code = 'KG' LEFT JOIN harvests h ON h.crop_cycle_id = cycles.id;
INSERT INTO produce_listings (farmer_id, listing_kind, harvest_id, crop_cycle_id, crop_id, quantity_total,
                              quantity_available, unit_id, ready_date, district_id, status, created_at)
SELECT farmer_id, listing_kind, harvest_id, crop_cycle_id, crop_id, 50, 50, unit_id, ready_date, district_id, 'CLOSED',
       created_at - interval '90 days'
FROM produce_listings WHERE harvest_id IS NOT NULL ORDER BY id LIMIT 2000;

-- 3 open offers on every second listing
INSERT INTO offers (listing_id, buyer_id, price_per_unit, quantity, total_value, expires_at)
SELECT l.id, people.user_id, 90, 10, 900, now() + interval '3 days'
FROM produce_listings l
    CROSS JOIN generate_series(0, 2) o
    JOIN people ON people.kind = 'buyer' AND people.n = 1 + (l.id + o * 61) % 200
WHERE l.status = 'ACTIVE' AND l.id % 2 = 0;

-- --- Prices: 24 crops, 20 markets, 2 price types, 104 days = 99,840 -----------------------------
INSERT INTO price_imports (source_id, report_date, method, status, rows_imported, finished_at)
SELECT 1, current_date - day, 'AUTO', 'SUCCEEDED', 960, now() FROM generate_series(1, 104) day;
INSERT INTO market_prices (crop_id, market_id, source_id, import_id, price_type, unit_id, price_min_lkr,
                           price_max_lkr, price_avg_lkr, report_date)
SELECT crops.id, markets.id, 1, i.id, type, units.id, 90, 130, 100 + crops.id, i.report_date
FROM price_imports i
    CROSS JOIN crops
    CROSS JOIN markets
    CROSS JOIN (VALUES ('WHOLESALE'), ('RETAIL')) types (type)
    JOIN units ON units.code = 'KG';

-- --- Guidance: 300 published articles. Test text only, never farming advice ---------------------
INSERT INTO guidance_articles (article_type, crop_id, crop_stage, topic, translation_group_id, language, title, body,
                               source_name, status, reviewed_by, reviewed_at, published_at)
SELECT 'GUIDE', crop_ids.id, 'GROWING', (ARRAY['PLANTING', 'IRRIGATION', 'HARVEST'])[1 + a % 3], gen_random_uuid(), 'EN',
       'Test article ' || a, repeat('Test text. ', 200), 'Test source', 'PUBLISHED', people.user_id, now(), now()
FROM generate_series(1, 300) a JOIN crop_ids ON crop_ids.n = a % 24 JOIN people ON people.kind = 'admin';

-- --- Reminders and notifications ----------------------------------------------------------------
INSERT INTO farm_reminders (farmer_id, crop_cycle_id, plot_id, reminder_type, due_at, status)
SELECT farmer_id, id, plot_id, 'WATERING', now() + (r - 5) * interval '1 day', CASE WHEN r < 4 THEN 'DONE' ELSE 'OPEN' END
FROM cycles, generate_series(1, 8) r WHERE status = 'ACTIVE';
INSERT INTO notifications (user_id, type, params, link, event_key, read_at)
SELECT user_id, 'CROP_REMINDER', '{"work": "WATERING"}', '/farm/reminders', 'load-test-' || m,
       CASE WHEN m > 5 THEN now() END
FROM people, generate_series(1, 40) m;

COMMIT;

VACUUM ANALYZE;

SELECT (SELECT count(*) FROM produce_listings WHERE status = 'ACTIVE') AS active_listings,
       (SELECT count(*) FROM market_prices) AS prices,
       (SELECT count(*) FROM crop_cycles) AS crops_on_plots,
       (SELECT count(*) FROM offers) AS offers;
