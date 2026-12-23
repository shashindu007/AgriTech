#!/usr/bin/env bash
# Creates the database users and schema for AgriTech Connect.
#
# Runs once as the Postgres superuser, on the first start of an empty database
# (docker-entrypoint-initdb.d). Also used by the backend tests (TestcontainersConfiguration).
#
#   agritech_migrator  owns schema "agritech" and every table in it. Only Flyway logs in as this user.
#   agritech_app       the running application. Can read and write rows, but cannot create,
#                      change or drop tables (least privilege).
#
# Required environment variables: POSTGRES_USER, POSTGRES_DB,
# AGRITECH_MIGRATOR_PASSWORD, AGRITECH_APP_PASSWORD.
set -euo pipefail

: "${AGRITECH_MIGRATOR_PASSWORD:?AGRITECH_MIGRATOR_PASSWORD is not set}"
: "${AGRITECH_APP_PASSWORD:?AGRITECH_APP_PASSWORD is not set}"

# Passwords are passed as psql variables and quoted by psql (:'name'), never pasted into the SQL text.
psql -v ON_ERROR_STOP=1 \
	--username "$POSTGRES_USER" \
	--dbname "$POSTGRES_DB" \
	--set migrator_password="$AGRITECH_MIGRATOR_PASSWORD" \
	--set app_password="$AGRITECH_APP_PASSWORD" \
	--set db_name="$POSTGRES_DB" <<-'SQL'
	-- Extensions need more rights than the migration user has, so they are installed here and not
	-- in a Flyway migration. pg_trgm finds words with small typing mistakes (produce search, ATC-057).
	CREATE EXTENSION IF NOT EXISTS postgis;
	CREATE EXTENSION IF NOT EXISTS pg_trgm SCHEMA public;

	CREATE ROLE agritech_migrator LOGIN PASSWORD :'migrator_password';
	CREATE ROLE agritech_app LOGIN PASSWORD :'app_password';

	-- Nobody gets access to this database unless granted below.
	REVOKE ALL ON DATABASE :"db_name" FROM PUBLIC;
	GRANT CONNECT ON DATABASE :"db_name" TO agritech_migrator, agritech_app;

	-- "public" only holds the extensions (types and functions): both users may use it, nobody may create in it.
	REVOKE ALL ON SCHEMA public FROM PUBLIC;
	GRANT USAGE ON SCHEMA public TO agritech_migrator, agritech_app;

	-- The application schema belongs to the migration user, so Flyway can create tables in it.
	CREATE SCHEMA agritech AUTHORIZATION agritech_migrator;
	GRANT USAGE ON SCHEMA agritech TO agritech_app;

	-- Every table / sequence that agritech_migrator creates later (through Flyway) is automatically
	-- readable and writable by agritech_app. No GRANT is needed in each migration.
	ALTER DEFAULT PRIVILEGES FOR ROLE agritech_migrator IN SCHEMA agritech
		GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO agritech_app;
	ALTER DEFAULT PRIVILEGES FOR ROLE agritech_migrator IN SCHEMA agritech
		GRANT USAGE, SELECT ON SEQUENCES TO agritech_app;

	-- Unqualified table names resolve to "agritech" first, then the extensions in "public".
	ALTER ROLE agritech_migrator SET search_path = agritech, public;
	ALTER ROLE agritech_app SET search_path = agritech, public;
	SQL
