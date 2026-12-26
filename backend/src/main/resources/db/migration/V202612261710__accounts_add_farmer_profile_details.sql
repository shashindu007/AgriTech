-- The rest of the farmer profile (ATC-004, ER diagram area 01; owned by the accounts module).
--
-- Every new field is optional: a farmer who signed up before has only the district. The phone
-- number and the village are private; other users see them only when the farmer shares them
-- (privacy controls, ATC-006).
ALTER TABLE farmer_profiles
    ADD COLUMN village       VARCHAR(100),
    ADD COLUMN contact_phone VARCHAR(12),
    ADD COLUMN farming_since SMALLINT,
    ADD COLUMN about         VARCHAR(500),
    ADD CONSTRAINT farmer_profiles_phone_check CHECK (contact_phone ~ '^\+94[0-9]{9}$'),
    -- The year the farmer started farming; the service also refuses a year in the future
    ADD CONSTRAINT farmer_profiles_farming_since_check CHECK (farming_since BETWEEN 1940 AND 2100);
