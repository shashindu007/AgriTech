#!/usr/bin/env bash
# Restores an encrypted backup from Cloudflare R2 into a FRESH database and checks it (ATC-106).
# Run by a person (never by CI), for the restore drill or a real recovery: docs/runbook/backup-restore.md.
#
#   restore.sh <staging|production> --list
#   restore.sh <staging|production> <object-key> <target-db> [--identity <file>] [--force]
#
#   object-key   as shown by --list, e.g. daily/2026-11-03.dump.age or weekly/2026-W45.dump.age
#   target-db    database to create, e.g. agritech_restore_drill. Restoring into the live database
#                "agritech" needs --force AND a stopped backend.
#   --identity   file with the age PRIVATE key. Without it, the key is read from stdin (paste it,
#                then Ctrl-D) into memory-backed /dev/shm and deleted on exit. Never pass the key
#                itself as an argument.
#   --force      replace a target database that already has tables.
#
# An existing database is dropped only after the backup is downloaded, its sha256 is checked and the
# private key has opened it. If any of these fails, the old database is still there.
# The decrypted dump is streamed straight into pg_restore and never written to disk. pg_restore runs
# in one transaction: the target ends up either complete or empty. Table owners are kept
# (agritech_migrator owns the tables, agritech_app gets rows only), so the init script's roles must exist.
#
# Exit codes: 0 restored and all checks passed, 1 failed or a check failed, 64 wrong usage.
set -Eeuo pipefail

SCRIPT_NAME=restore
# shellcheck source=infra/scripts/lib.sh
source "$(dirname "$(readlink -f "$0")")/lib.sh"
trap 'log "unexpected error on line $LINENO"' ERR

usage() {
	cat >&2 <<-'EOF'
		usage: restore.sh <staging|production> --list
		       restore.sh <staging|production> <object-key> <target-db> [--identity <file>] [--force]
	EOF
	exit 64
}

[[ $# -ge 2 ]] || usage
ENV_ARG="$1"
shift
LIST=false
KEY=""
TARGET=""
IDENTITY=""
FORCE=false
if [[ "$1" == --list ]]; then
	[[ $# -eq 1 ]] || usage
	LIST=true
else
	[[ $# -ge 2 ]] || usage
	KEY="$1"
	TARGET="$2"
	shift 2
	while (($# > 0)); do
		case "$1" in
		--identity)
			[[ $# -ge 2 ]] || usage
			IDENTITY="$2"
			shift 2
			;;
		--force)
			FORCE=true
			shift
			;;
		*) usage ;;
		esac
	done
	[[ "$KEY" =~ ^(daily|weekly)/[0-9A-Za-z-]+\.dump\.age$ ]] || die "object key must look like daily/2026-11-03.dump.age, got '$KEY'" 64
	[[ "$TARGET" =~ ^[a-z_][a-z0-9_]{0,62}$ ]] || die "target database name must be lower-case letters, digits and _" 64
	[[ "$TARGET" != postgres && "$TARGET" != template0 && "$TARGET" != template1 ]] || die "refusing to restore into '$TARGET'" 64
fi

require_cmd docker flock age rclone sha256sum
use_env "$ENV_ARG"
require_service postgres
use_r2

if $LIST; then
	for folder in daily weekly; do
		echo "== $folder"
		rclone lsl --include '*.dump.age' "$R2_BASE/$folder/" 2>/dev/null | sort -k 4 || true
	done
	exit 0
fi

WORK="$(mktemp -d)"
SECRET_DIR=""
cleanup() {
	rm -rf "$WORK"
	[[ -n "$SECRET_DIR" ]] && rm -rf "$SECRET_DIR"
	return 0
}
trap cleanup EXIT

if [[ -z "$IDENTITY" ]]; then
	SECRET_DIR="$(mktemp -d -p /dev/shm 2>/dev/null || mktemp -d)"
	chmod 700 "$SECRET_DIR"
	IDENTITY="$SECRET_DIR/identity"
	[[ -t 0 ]] && echo "Paste the age private key (AGE-SECRET-KEY-1...), then press Ctrl-D:" >&2
	(umask 077 && cat >"$IDENTITY")
fi
[[ -r "$IDENTITY" ]] || die "cannot read the age identity file '$IDENTITY'"
grep -q '^AGE-SECRET-KEY-1' "$IDENTITY" || die "the identity does not contain an age private key (AGE-SECRET-KEY-1...)"

acquire_lock
STARTED=$SECONDS

roles="$(pg_sql postgres postgres <<<"select count(*) from pg_roles where rolname in ('agritech_migrator', 'agritech_app');")"
[[ "$roles" == 2 ]] || die "roles agritech_migrator and agritech_app are missing: start postgres with the init script first (infra/docker/postgres/init)"

REPLACE=false
exists="$(pg_sql postgres postgres -v db="$TARGET" <<<"select count(*) from pg_database where datname = :'db';")"
if [[ "$exists" == 1 ]]; then
	tables="$(pg_sql postgres "$TARGET" <<<"select count(*) from pg_tables where schemaname = 'agritech';")"
	if ((tables > 0)) && ! $FORCE; then
		die "database '$TARGET' already has $tables tables. Pick a new name, or add --force to replace it" 64
	fi
	if [[ "$TARGET" == agritech ]]; then
		$FORCE || die "restoring into the live database needs --force" 64
		[[ -z "$(compose ps -q --status running backend 2>/dev/null || true)" ]] \
			|| die "the backend is running: stop it first ($ENV_DIR: docker compose stop backend)"
	fi
	REPLACE=true
fi

log "downloading $R2_BASE/$KEY"
# A few quick tries: with no connection the restore stops in under a minute, nothing is dropped
rclone copyto --retries 2 --low-level-retries 3 "$R2_BASE/$KEY" "$WORK/backup.dump.age"
MANIFEST="{}"
if rclone copyto "$R2_BASE/$KEY.json" "$WORK/manifest.json" 2>/dev/null; then
	MANIFEST="$(cat "$WORK/manifest.json")"
else
	log "WARNING: no manifest next to the backup: size, checksum and row counts cannot be compared"
fi
manifest_field() {
	sed -n "s/.*\"$1\":\"\{0,1\}\([^\",}]*\).*/\1/p" <<<"$MANIFEST"
}

checks=()
failed=0
check() {
	checks+=("$(printf '%-6s %s' "$1" "$2")")
	[[ "$1" == FAIL ]] && failed=1
	return 0
}

expected_sha="$(manifest_field sha256)"
actual_sha="$(sha256sum "$WORK/backup.dump.age" | cut -d ' ' -f 1)"
if [[ -z "$expected_sha" ]]; then
	check WARN "checksum: no manifest to compare with"
elif [[ "$actual_sha" == "$expected_sha" ]]; then
	check PASS "checksum: sha256 matches the manifest"
else
	die "the downloaded backup is damaged: sha256 $actual_sha, manifest says $expected_sha"
fi

# The key is tested before anything is dropped: age checks the whole file, and nothing is saved
log "testing the private key on the backup"
age -d -i "$IDENTITY" <"$WORK/backup.dump.age" >/dev/null 2>"$WORK/age.err" \
	|| die "the backup cannot be decrypted with this key: $(head -n 1 "$WORK/age.err")"

# Last step before the restore: from here on, the old database is gone
if $REPLACE; then
	log "dropping existing database $TARGET"
	pg_sql postgres postgres -v db="$TARGET" >/dev/null <<<'drop database :"db" with (force);'
fi

log "creating database $TARGET"
pg_sql postgres postgres -v db="$TARGET" >/dev/null <<-'SQL'
	create database :"db" template template0;
	revoke all on database :"db" from public;
	grant connect on database :"db" to agritech_migrator, agritech_app;
SQL

log "decrypting and restoring into $TARGET (one transaction)"
age -d -i "$IDENTITY" <"$WORK/backup.dump.age" \
	| compose exec -T postgres pg_restore -U postgres -d "$TARGET" --exit-on-error --single-transaction --no-password

# --- Checks ------------------------------------------------------------------------------------
restored_version="$(pg_sql postgres "$TARGET" <<<"$FLYWAY_VERSION_SQL")"
failed_migrations="$(pg_sql postgres "$TARGET" <<<"select count(*) from agritech.flyway_schema_history where not success;")"
expected_version="$(manifest_field flyway_version)"
if [[ "$failed_migrations" != 0 ]]; then
	check FAIL "flyway: $failed_migrations failed migrations in flyway_schema_history"
elif [[ -z "$expected_version" ]]; then
	check WARN "flyway: version $restored_version (no manifest to compare with)"
elif [[ "$restored_version" == "$expected_version" ]]; then
	check PASS "flyway: version $restored_version, same as when the backup was made"
else
	check FAIL "flyway: version $restored_version, the backup was made at $expected_version"
fi

if postgis="$(pg_sql postgres "$TARGET" <<<"select postgis_lib_version();" 2>/dev/null)"; then
	check PASS "postgis: version $postgis is installed"
else
	check FAIL "postgis: extension missing"
fi

if pg_sql agritech_app "$TARGET" >/dev/null <<<"select count(*) from flyway_schema_history;"; then
	check PASS "app user: agritech_app can connect and read tables"
else
	check FAIL "app user: agritech_app cannot connect or read tables"
fi

restored_counts="$(pg_sql postgres "$TARGET" <<<"$ROW_COUNTS_SQL")"
expected_counts="$(sed -n 's/.*"row_counts":\({[^}]*}\).*/\1/p' <<<"$MANIFEST")"
if [[ -z "$expected_counts" ]]; then
	check WARN "row counts: $restored_counts (no manifest to compare with)"
elif [[ "$(tr -d ' ' <<<"$restored_counts")" == "$(tr -d ' ' <<<"$expected_counts")" ]]; then
	check PASS "row counts: all tables match the manifest"
else
	# Counted just before the dump, so rows written in between can differ: compare by hand
	check WARN "row counts differ (rows written while the backup ran?)"
	checks+=("         backup:   $expected_counts" "         restored: $restored_counts")
fi

echo
echo "Restore report: $ENV $KEY -> database $TARGET ($((SECONDS - STARTED))s)"
printf '  %s\n' "${checks[@]}"
if ((failed)); then
	echo "RESULT: FAILED"
	exit 1
fi
echo "RESULT: OK"
