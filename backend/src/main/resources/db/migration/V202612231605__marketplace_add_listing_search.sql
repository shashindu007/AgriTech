-- Produce search for buyers (ATC-057; owned by the marketplace module).

-- The search needs the extension pg_trgm. A new database gets it from
-- infra/docker/postgres/init/01-roles-and-schema.sh. A database that was made before needs it once,
-- installed by a superuser, because the migration user may not install extensions.
DO
$$
    BEGIN
        IF NOT EXISTS (SELECT 1 FROM pg_extension WHERE extname = 'pg_trgm') THEN
            RAISE EXCEPTION 'The database extension pg_trgm is missing. See "Add an extension" in infra/README.md.';
        END IF;
    END
$$;

-- Buyers see only active listings, the newest first
CREATE INDEX produce_listings_active_idx ON produce_listings (created_at DESC, id DESC) WHERE status = 'ACTIVE';
