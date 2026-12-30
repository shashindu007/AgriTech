# shellcheck shell=bash
# shellcheck disable=SC2034 # variables set here (LAST_ERROR, R2_BASE, *_SQL) are used by the scripts that source it
# Shared helpers for deploy.sh, backup.sh and restore.sh. Sourced by them, never run on its own.
#
# Server layout (docs/runbook/backup-restore.md):
#   $AGRITECH_HOME/scripts/            these scripts (owned by root, not writable by the deploy user)
#   $AGRITECH_HOME/<env>/compose.yaml  the environment's services (written by Kalshan)
#   $AGRITECH_HOME/<env>/.env          the environment's settings and secrets (never in Git)
#   $AGRITECH_HOME/<env>/.deploy/      state written by these scripts: last_good_tag, deploy.log, lock

AGRITECH_HOME="${AGRITECH_HOME:-/opt/agritech}"

log() {
	printf '%s [%s] %s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "${SCRIPT_NAME:-agritech}" "$*" >&2
}

# die <message> [exit code]. LAST_ERROR is kept for EXIT traps (backup.sh writes it to job_runs).
die() {
	LAST_ERROR="$1"
	log "ERROR: $1"
	exit "${2:-1}"
}

require_cmd() {
	local cmd
	for cmd in "$@"; do
		command -v "$cmd" >/dev/null 2>&1 || die "required command '$cmd' is not installed"
	done
}

# Sets ENV, ENV_DIR and STATE_DIR for one environment and checks the files every script needs.
use_env() {
	case "$1" in
	staging | production) ;;
	*) die "environment must be 'staging' or 'production', got '$1'" 64 ;;
	esac
	ENV="$1"
	ENV_DIR="$AGRITECH_HOME/$ENV"
	STATE_DIR="$ENV_DIR/.deploy"
	[[ -d "$ENV_DIR" ]] || die "contract: $ENV_DIR does not exist (see docs/runbook/backup-restore.md)"
	[[ -f "$ENV_DIR/compose.yaml" ]] || die "contract: $ENV_DIR/compose.yaml is missing"
	[[ -f "$ENV_DIR/.env" ]] || die "contract: $ENV_DIR/.env is missing"
	mkdir -p "$STATE_DIR"
	# compose.yaml requires BACKEND_TAG (${BACKEND_TAG:?}). Scripts that do not deploy only need it to
	# read the file, so they use the tag that is running now.
	export BACKEND_TAG="${BACKEND_TAG:-$(cat "$STATE_DIR/last_good_tag" 2>/dev/null || echo not-deployed)}"
}

compose() {
	docker compose --project-directory "$ENV_DIR" -f "$ENV_DIR/compose.yaml" --env-file "$ENV_DIR/.env" "$@"
}

# require_service <name>: fails when compose.yaml has no such service
require_service() {
	grep -qxF "$1" <<<"$(compose config --services)" || die "contract: $ENV_DIR/compose.yaml has no '$1' service"
}

# env_value <KEY>: one value from the environment's .env, read as text (the file is never sourced,
# so nothing in it runs as code). Surrounding quotes are removed.
env_value() {
	local value
	value="$(sed -n "s/^$1=//p" "$ENV_DIR/.env" | tail -n 1)"
	value="${value%\"}"
	value="${value#\"}"
	value="${value%\'}"
	value="${value#\'}"
	printf '%s' "$value"
}

# One deploy, backup or restore per environment at a time (a backup never runs during a migration).
acquire_lock() {
	exec 9>"$STATE_DIR/lock"
	flock -w "${LOCK_TIMEOUT:-900}" 9 \
		|| die "another deploy, backup or restore of '$ENV' is still running (lock: $STATE_DIR/lock)"
}

# Points rclone's remote "r2:" at the backup bucket from .env. Only environment variables are used:
# no rclone.conf with keys on disk, and no key on a command line (where `ps` could show it).
# Sets R2_BASE to r2:<bucket>/<env>.
use_r2() {
	local key
	for key in BACKUP_R2_ENDPOINT BACKUP_R2_BUCKET BACKUP_R2_ACCESS_KEY_ID BACKUP_R2_SECRET_ACCESS_KEY; do
		[[ -n "$(env_value "$key")" ]] || die "contract: $key is missing in $ENV_DIR/.env (see docs/runbook/backup-restore.md)"
	done
	export RCLONE_CONFIG=/dev/null
	export RCLONE_CONFIG_R2_TYPE=s3
	export RCLONE_CONFIG_R2_PROVIDER=Cloudflare
	export RCLONE_CONFIG_R2_NO_CHECK_BUCKET=true
	RCLONE_CONFIG_R2_ENDPOINT="$(env_value BACKUP_R2_ENDPOINT)"
	RCLONE_CONFIG_R2_ACCESS_KEY_ID="$(env_value BACKUP_R2_ACCESS_KEY_ID)"
	RCLONE_CONFIG_R2_SECRET_ACCESS_KEY="$(env_value BACKUP_R2_SECRET_ACCESS_KEY)"
	export RCLONE_CONFIG_R2_ENDPOINT RCLONE_CONFIG_R2_ACCESS_KEY_ID RCLONE_CONFIG_R2_SECRET_ACCESS_KEY
	R2_BASE="r2:$(env_value BACKUP_R2_BUCKET)/$ENV"
}

# psql inside the environment's postgres container, over the local socket (no password needed there).
# pg_sql <user> <database> [psql args...]: SQL comes from stdin, values are passed with -v name=value
# and quoted by psql (:'name'), never pasted into the SQL text.
pg_sql() {
	local user="$1" db="$2"
	shift 2
	compose exec -T postgres psql -X -q -At -v ON_ERROR_STOP=1 -U "$user" -d "$db" "$@"
}

# Row counts of every table in schema "agritech", as one JSON object (used by backup and restore).
ROW_COUNTS_SQL="select coalesce(json_object_agg(table_name, (xpath('/row/c/text()',
  query_to_xml(format('select count(*) as c from %I.%I', table_schema, table_name), false, true, '')))[1]::text::bigint
  order by table_name), '{}') from information_schema.tables where table_schema = 'agritech' and table_type = 'BASE TABLE';"

FLYWAY_VERSION_SQL="select coalesce((select version from agritech.flyway_schema_history
  where success and version is not null order by installed_rank desc limit 1), 'none');"

# Masks values after words like password/secret/token, for logs that are printed or uploaded.
redact() {
	sed -E \
		-e 's/(authorization[[:space:]]*[=:][[:space:]]*)[^,;"]+/\1[REDACTED]/Ig' \
		-e 's/((password|passwd|secret|token|api[_-]?key|credential)[^=:[:space:]]*[[:space:]]*[=:][[:space:]]*)[^[:space:],;"]+/\1[REDACTED]/Ig'
}
