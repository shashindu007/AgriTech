-- Where a plot is (ATC-011). Optional: a farmer picks it on the map or types the coordinates.
--
-- The exact place is private. Other users may see it only when share_exact_location is true;
-- until then they see at most the district. No screen offers to share it yet.
ALTER TABLE plots
    ADD COLUMN location             geography(Point, 4326),
    ADD COLUMN share_exact_location BOOLEAN NOT NULL DEFAULT FALSE;
