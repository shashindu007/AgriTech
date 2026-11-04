#!/usr/bin/env bash
# Deploys one backend image to staging or production, waits until it is healthy, and goes back to
# the last good version if it is not.
#
#   deploy.sh <staging|production> <tag>
#
#   tag   sha-<7 hex chars>  a commit built by CI (staging only)
#         vX.Y.Z             a released version (staging and production)
#         Never "main" or "latest": they move, so you could not tell what runs or go back.
#
# Flyway migrates the database when the new backend starts. Going back to the old image does NOT
# undo a migration, so migrations must work with the previous version too (docs/rules/backend.md).
#
# Needs the server contract in docs/runbook/deploy.md. Settings (environment variables):
#   AGRITECH_HOME    default /opt/agritech
#   HEALTH_TIMEOUT   seconds to wait for a healthy backend, default 240
#
# The last stdout line is machine-readable, for the deploy workflow:
#   DEPLOY_RESULT env=<env> tag=<tag> previous=<tag|none> result=<deployed|rolled_back|failed|rollback_failed>
#
# Exit codes: 0 deployed, 1 failed (rolled back, or nothing to roll back to), 2 failed AND the
# rollback failed (the backend is down: act now), 64 wrong usage.
set -Eeuo pipefail

SCRIPT_NAME=deploy
# shellcheck source=infra/scripts/lib.sh
source "$(dirname "$(readlink -f "$0")")/lib.sh"
trap 'log "unexpected error on line $LINENO"' ERR

usage() {
	echo "usage: deploy.sh <staging|production> <sha-xxxxxxx|vX.Y.Z>" >&2
	exit 64
}

[[ $# -eq 2 ]] || usage
TAG="$2"
if [[ "$TAG" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
	:
elif [[ "$TAG" =~ ^sha-[0-9a-f]{7}$ ]]; then
	[[ "$1" == staging ]] || die "production only runs released versions (vX.Y.Z), got '$TAG'" 64
else
	die "tag must be sha-<7 hex chars> or vX.Y.Z, got '$TAG'" 64
fi

require_cmd docker curl flock
export BACKEND_TAG="$TAG"
use_env "$1"
require_service backend

HEALTH_TIMEOUT="${HEALTH_TIMEOUT:-240}"
BACKEND_PORT="$(env_value BACKEND_PORT)"
[[ "$BACKEND_PORT" =~ ^[0-9]+$ ]] || die "contract: BACKEND_PORT (a number) is missing in $ENV_DIR/.env"
HEALTH_URL="http://127.0.0.1:$BACKEND_PORT/actuator/health"

acquire_lock

# The version running now: what deploy.sh recorded last, else what the container runs.
running_tag() {
	local id image
	id="$(compose ps -q backend 2>/dev/null || true)"
	[[ -n "$id" ]] || return 0
	image="$(docker inspect --format '{{.Config.Image}}' "$id" 2>/dev/null || true)"
	if [[ "$image" == *:* ]]; then
		printf '%s' "${image##*:}"
	fi
}
PREVIOUS="$(cat "$STATE_DIR/last_good_tag" 2>/dev/null || running_tag)"

wait_healthy() {
	local deadline=$((SECONDS + HEALTH_TIMEOUT)) code
	while ((SECONDS < deadline)); do
		code="$(curl -s -o /dev/null -w '%{http_code}' --max-time 5 "$HEALTH_URL" || true)"
		[[ "$code" == 200 ]] && return 0
		sleep 5
	done
	log "health check $HEALTH_URL did not answer 200 within ${HEALTH_TIMEOUT}s (last answer: ${code:-none})"
	return 1
}

deploy_tag() {
	export BACKEND_TAG="$1"
	log "pulling backend $1"
	compose pull --quiet backend || return 1
	log "starting backend $1 (Flyway migrates on startup)"
	compose up -d --wait --wait-timeout "$HEALTH_TIMEOUT" backend || return 1
	wait_healthy
}

show_logs() {
	log "last backend log lines (values after password/secret/token are masked):"
	compose logs --no-color --tail 80 backend 2>&1 | redact >&2 || true
}

# Keeps the 3 newest backend images (plus the running one) for fast rollbacks; removes the rest.
prune_images() {
	local repo tag kept=0
	repo="$(docker inspect --format '{{.Config.Image}}' "$(compose ps -q backend)")"
	repo="${repo%:*}"
	while read -r tag; do
		[[ -z "$tag" || "$tag" == "<none>" ]] && continue
		if [[ "$tag" == "$TAG" || "$tag" == "$PREVIOUS" ]] || ((kept < 3)); then
			kept=$((kept + 1))
			continue
		fi
		docker image rm "$repo:$tag" >/dev/null 2>&1 && log "removed old image $repo:$tag" || true
	done < <(docker image ls "$repo" --format '{{.Tag}}')
}

finish() {
	local result="$1" code="$2"
	printf '%s env=%s tag=%s previous=%s result=%s user=%s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)" \
		"$ENV" "$TAG" "${PREVIOUS:-none}" "$result" "${SUDO_USER:-$(id -un)}" >>"$STATE_DIR/deploy.log"
	echo "DEPLOY_RESULT env=$ENV tag=$TAG previous=${PREVIOUS:-none} result=$result"
	exit "$code"
}

log "deploying $TAG to $ENV (running now: ${PREVIOUS:-nothing})"
if deploy_tag "$TAG"; then
	printf '%s\n' "$TAG" >"$STATE_DIR/last_good_tag.tmp"
	mv "$STATE_DIR/last_good_tag.tmp" "$STATE_DIR/last_good_tag"
	prune_images
	log "deployed $TAG to $ENV: $(docker inspect --format '{{index .RepoDigests 0}}' "$(compose images -q backend)" 2>/dev/null || echo "$TAG")"
	finish deployed 0
fi

show_logs
if [[ -z "$PREVIOUS" || "$PREVIOUS" == "$TAG" ]]; then
	log "deploy of $TAG failed and there is no other version to go back to"
	finish failed 1
fi

log "deploy of $TAG failed: going back to $PREVIOUS"
if deploy_tag "$PREVIOUS"; then
	log "rolled back to $PREVIOUS, $ENV is healthy again"
	finish rolled_back 1
fi
show_logs
log "ROLLBACK FAILED: $ENV backend is not healthy. Follow docs/runbook/deploy.md, 'Rollback failed'."
finish rollback_failed 2
