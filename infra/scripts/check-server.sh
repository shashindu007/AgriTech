#!/usr/bin/env bash
# Checks one running environment on the server: healthy, the right CPU type, no open ports, and the
# rights of the database users. It only reads, so it is safe on production at any time.
#
#   check-server.sh <staging|production>
#
# Used by .github/workflows/server-rehearsal.yml and after the server setup. Needs docker and curl, and
# the folder /opt/agritech/<env> with compose.yaml and .env (another place: AGRITECH_HOME).
#
# Exit codes: 0 everything passed, 1 a check failed, 64 wrong usage.
set -Eeuo pipefail

ENVIRONMENT="${1:-}"
if [[ $# -ne 1 || ! "$ENVIRONMENT" =~ ^(staging|production)$ ]]; then
	echo "usage: check-server.sh <staging|production>" >&2
	exit 64
fi
FOLDER="${AGRITECH_HOME:-/opt/agritech}/$ENVIRONMENT"
# compose.yaml needs a tag to be read; this script starts nothing
export BACKEND_TAG="${BACKEND_TAG:-not-used}"

compose() {
	docker compose --project-directory "$FOLDER" -f "$FOLDER/compose.yaml" --env-file "$FOLDER/.env" "$@"
}

failed=0
# check <what> <command...>: PASS when the command succeeds
check() {
	local what="$1"
	shift
	if "$@"; then
		echo "PASS  $what"
	else
		echo "FAIL  $what"
		failed=1
	fi
}

container() { compose ps -aq "$1"; }

healthy() { [[ "$(docker inspect -f '{{.State.Health.Status}}' "$(container "$1")" 2>/dev/null)" == healthy ]]; }

enough_memory() { [[ "$(docker inspect -f '{{.State.OOMKilled}}' "$(container "$1")" 2>/dev/null)" == false ]]; }

# An image for another CPU can run with emulation, but far too slowly
same_cpu() { [[ "$(compose exec -T "$1" uname -m 2>/dev/null)" == "$(uname -m)" ]]; }

no_ports() { [[ -n "$(container "$1")" && -z "$(docker port "$(container "$1")")" ]]; }

only_localhost() {
	local ports
	ports="$(docker port "$(container "$1")" 2>/dev/null)"
	[[ -n "$ports" ]] && ! grep -qv -- '-> 127\.0\.0\.1:' <<<"$ports"
}

BACKEND="http://$(docker port "$(container backend)" 8080 2>/dev/null | head -n 1 || true)"
status() { curl -s -o /dev/null -m 10 -w '%{http_code}' "$BACKEND$1" || true; }
answers() { [[ "$(status "$1")" == "$2" ]]; }
hidden() { [[ "$(status "$1")" =~ ^(401|403|404)$ ]]; }

# sql <question with the answer true or false>
sql() {
	[[ "$(compose exec -T postgres psql -X -q -At -v ON_ERROR_STOP=1 -U postgres -d agritech -c "$1" 2>/dev/null)" == t ]]
}

for service in postgres valkey backend; do
	check "$service is healthy" healthy "$service"
	check "$service runs on the CPU type of this server ($(uname -m))" same_cpu "$service"
	check "$service was not stopped for using too much memory" enough_memory "$service"
done

check "the database has no port outside Docker" no_ports postgres
check "the cache has no port outside Docker" no_ports valkey
check "the backend is only open for this server (Caddy)" only_localhost backend
check "/health answers 200" answers /health 200
if [[ "$ENVIRONMENT" == production ]]; then
	check "the list of all endpoints is hidden" hidden /v3/api-docs
fi

check "all migrations worked" \
	sql "select count(*) > 0 and bool_and(success) from agritech.flyway_schema_history"
check "the extensions postgis and pg_trgm are there" \
	sql "select count(*) = 2 from pg_extension where extname in ('postgis', 'pg_trgm')"
check "every table belongs to agritech_migrator" \
	sql "select count(*) > 0 and bool_and(tableowner = 'agritech_migrator') from pg_tables where schemaname = 'agritech'"
check "no user of ours is an administrator of the database" \
	sql "select count(*) = 2 and not bool_or(rolsuper or rolcreatedb or rolcreaterole) from pg_roles where rolname in ('agritech_migrator', 'agritech_app')"
check "agritech_app can read and write rows" \
	sql "select has_table_privilege('agritech_app', 'agritech.users', 'SELECT') and has_table_privilege('agritech_app', 'agritech.users', 'INSERT')"
check "agritech_app cannot create tables" \
	sql "select not has_schema_privilege('agritech_app', 'agritech', 'CREATE') and not has_schema_privilege('agritech_app', 'public', 'CREATE')"
# A list with a comma means "one of these is enough"
check "agritech_app cannot change the audit history" \
	sql "select not has_table_privilege('agritech_app', 'agritech.audit_logs', 'UPDATE, DELETE, TRUNCATE')"

if ((failed)); then
	echo "RESULT: FAILED"
	exit 1
fi
echo "RESULT: OK"
