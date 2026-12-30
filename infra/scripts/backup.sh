#!/usr/bin/env bash
# Encrypted database backup to Cloudflare R2 (ATC-106). Runs nightly from systemd
# (systemd/agritech-backup@.timer) and before every production deploy.
#
#   backup.sh <staging|production>
#
#  1. Records a RUNNING row in job_runs (as agritech_app).
#  2. pg_dump (custom format) inside the postgres container, encrypted with age as it streams out:
#     the unencrypted dump never touches the disk. The server holds only the PUBLIC age key, so
#     nobody who breaks into the server can read old backups.
#  3. Uploads <env>/daily/YYYY-MM-DD.dump.age plus a manifest (.json: size, sha256, Flyway version,
#     row counts; no data) and downloads it again to check it byte for byte (sha256).
#  4. The first good backup of each ISO week is also kept as <env>/weekly/YYYY-Www.dump.age.
#  5. Keeps the newest 7 daily and 4 weekly backups and deletes older ones. Counted, not dated:
#     if backups stop for a week, the last good ones are never deleted.
#  6. Sets the row to SUCCEEDED or FAILED (with the error), also when the script fails half-way,
#     and exits non-zero on failure, so systemd and monitoring see it.
#
# Settings come from $AGRITECH_HOME/<env>/.env, see docs/runbook/backup-restore.md.
set -Eeuo pipefail

SCRIPT_NAME=backup
# shellcheck source=infra/scripts/lib.sh
source "$(dirname "$(readlink -f "$0")")/lib.sh"

KEEP_DAILY=7
KEEP_WEEKLY=4
JOB_NAME=DB_BACKUP

usage() {
	echo "usage: backup.sh <staging|production>" >&2
	exit 64
}

[[ $# -eq 1 ]] || usage
require_cmd docker flock age rclone sha256sum
use_env "$1"
require_service postgres
use_r2
read -r -a recipients <<<"$(env_value BACKUP_AGE_RECIPIENTS)"
((${#recipients[@]} > 0)) || die "contract: BACKUP_AGE_RECIPIENTS (age public key, age1...) is missing in $ENV_DIR/.env"
age_args=()
for recipient in "${recipients[@]}"; do
	[[ "$recipient" =~ ^age1[0-9a-z]{58}$ ]] || die "BACKUP_AGE_RECIPIENTS: '$recipient' is not an age public key (age1...)"
	age_args+=(-r "$recipient")
done

acquire_lock

WORK="$(mktemp -d)"
chmod 700 "$WORK"
RUN_ID=""
LAST_ERROR=""
DETAILS="{}"

finish_run() {
	pg_sql agritech_app agritech -v id="$RUN_ID" -v status="$1" -v error="$2" -v details="$DETAILS" >/dev/null <<-'SQL'
		update job_runs
		set status = :'status', finished_at = now(), error_message = nullif(:'error', ''),
		    details = coalesce(details, '{}'::jsonb) || :'details'::jsonb
		where id = :id;
	SQL
}

on_exit() {
	local code=$?
	rm -rf "$WORK"
	if [[ -n "$RUN_ID" ]]; then
		if ((code == 0)); then
			finish_run SUCCEEDED "" || { log "backup uploaded, but job_runs row $RUN_ID could not be set to SUCCEEDED"; code=1; }
		else
			finish_run FAILED "$(printf '%s' "${LAST_ERROR:-exit code $code}" | redact | head -c 2000)" \
				|| log "job_runs row $RUN_ID could not be set to FAILED"
		fi
	fi
	exit "$code"
}
trap on_exit EXIT
trap 'LAST_ERROR="failed on line $LINENO: $BASH_COMMAND"; log "$LAST_ERROR"' ERR

# json_set <key> <value> [num]: adds a value to DETAILS (text, or a number with "num").
# Only used with values this script made (keys, sizes, hashes): none contains a quote.
json_set() {
	local value="\"$2\""
	[[ "${3:-}" == num ]] && value="$2"
	if [[ "$DETAILS" == "{}" ]]; then DETAILS="{\"$1\":$value}"; else DETAILS="${DETAILS%\}},\"$1\":$value}"; fi
}

RUN_ID="$(pg_sql agritech_app agritech -v job="$JOB_NAME" -v env="$ENV" <<-'SQL'
	insert into job_runs (job_name, details) values (:'job', jsonb_build_object('env', :'env')) returning id;
SQL
)" || {
	RUN_ID=""
	die "could not record the start in job_runs (is the database up? did Flyway create job_runs?)"
}
[[ "$RUN_ID" =~ ^[0-9]+$ ]] || {
	RUN_ID=""
	die "unexpected answer from job_runs insert"
}
log "backup run $RUN_ID of $ENV started"

DAY="$(date -u +%F)"
WEEK="$(date -u +%G-W%V)"
DAILY_KEY="daily/$DAY.dump.age"
WEEKLY_KEY="weekly/$WEEK.dump.age"
FILE="$WORK/backup.dump.age"

FLYWAY_VERSION="$(pg_sql postgres agritech <<<"$FLYWAY_VERSION_SQL")"
ROW_COUNTS="$(pg_sql postgres agritech <<<"$ROW_COUNTS_SQL")"
PG_VERSION="$(pg_sql postgres agritech <<<"show server_version;")"

log "dumping and encrypting database agritech (Flyway version $FLYWAY_VERSION)"
compose exec -T postgres pg_dump -U postgres -d agritech --format=custom --compress=6 \
	| age "${age_args[@]}" >"$FILE"

BYTES="$(stat -c %s "$FILE")"
((BYTES > 1024)) || die "the encrypted dump is only $BYTES bytes: pg_dump did not produce a real backup"
SHA256="$(sha256sum "$FILE" | cut -d ' ' -f 1)"
printf '{"env":"%s","created_at":"%s","object":"%s","bytes":%s,"sha256":"%s","flyway_version":"%s","postgres_version":"%s","row_counts":%s}\n' \
	"$ENV" "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$DAILY_KEY" "$BYTES" "$SHA256" "$FLYWAY_VERSION" "$PG_VERSION" "$ROW_COUNTS" \
	>"$WORK/manifest.json"

log "uploading $R2_BASE/$DAILY_KEY ($BYTES bytes)"
rclone copyto --retries 3 "$FILE" "$R2_BASE/$DAILY_KEY"
rclone copyto --retries 3 "$WORK/manifest.json" "$R2_BASE/$DAILY_KEY.json"

# The object in R2 must be exactly the file we made (catches truncated or corrupted uploads)
REMOTE_SHA256="$(rclone cat "$R2_BASE/$DAILY_KEY" | sha256sum | cut -d ' ' -f 1)"
[[ "$REMOTE_SHA256" == "$SHA256" ]] || die "uploaded backup does not match: sha256 $REMOTE_SHA256, expected $SHA256"
json_set object "$DAILY_KEY"
json_set bytes "$BYTES" num
json_set sha256 "$SHA256"
json_set flyway_version "$FLYWAY_VERSION"
log "upload checked (sha256 $SHA256)"

# No pipe into grep -q: it stops early, and with pipefail that can look like "not found"
if ! grep -qxF "$WEEK.dump.age" <<<"$(rclone lsf --files-only "$R2_BASE/weekly/" 2>/dev/null)"; then
	rclone copyto "$R2_BASE/$DAILY_KEY" "$R2_BASE/$WEEKLY_KEY"
	rclone copyto "$R2_BASE/$DAILY_KEY.json" "$R2_BASE/$WEEKLY_KEY.json"
	json_set weekly "$WEEKLY_KEY"
	log "kept as this week's backup: $WEEKLY_KEY"
fi

# prune <folder> <how many to keep>: object names are dates, so sorted by name = sorted by age
prune() {
	local folder="$1" keep="$2" deleted=0 i
	local -a names
	mapfile -t names < <(rclone lsf --files-only --include '*.dump.age' "$R2_BASE/$folder/" | sort)
	for ((i = 0; i < ${#names[@]} - keep; i++)); do
		rclone deletefile "$R2_BASE/$folder/${names[i]}"
		rclone deletefile "$R2_BASE/$folder/${names[i]}.json" 2>/dev/null || true
		log "deleted old backup $folder/${names[i]}"
		deleted=$((deleted + 1))
	done
	json_set "pruned_$folder" "$deleted" num
}
prune daily "$KEEP_DAILY"
prune weekly "$KEEP_WEEKLY"

log "backup run $RUN_ID of $ENV finished: $DAILY_KEY"
