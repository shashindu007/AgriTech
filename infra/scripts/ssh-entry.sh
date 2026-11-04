#!/usr/bin/env bash
# The only thing the GitHub Actions deploy keys may run on the server ("forced command").
#
# Set in ~deploy/.ssh/authorized_keys, one key per environment (docs/runbook/deploy.md):
#   command="/opt/agritech/scripts/ssh-entry.sh staging",restrict ssh-ed25519 AAAA... github-deploy-staging
#
# Whatever command the client asks for arrives in SSH_ORIGINAL_COMMAND. Only these are accepted,
# and only for the environment the key belongs to:
#   deploy <env> <tag>
#   backup <env>
# Nothing is passed through a shell (no eval), so ";", "$(...)" and the like are never run.
set -Eeuo pipefail

SCRIPT_NAME=ssh-entry
# shellcheck source=infra/scripts/lib.sh
source "$(dirname "$(readlink -f "$0")")/lib.sh"
SCRIPTS="$(dirname "$(readlink -f "$0")")"

[[ $# -eq 1 ]] || die "authorized_keys must pass the key's environment: ssh-entry.sh <staging|production>" 64
ALLOWED_ENV="$1"

request="${SSH_ORIGINAL_COMMAND:-}"
[[ "$request" =~ ^[A-Za-z0-9._\ -]{1,100}$ ]] || die "rejected command (unexpected characters or length)" 64
read -r -a args <<<"$request"

[[ "${args[1]:-}" == "$ALLOWED_ENV" ]] \
	|| die "rejected: this key may only act on '$ALLOWED_ENV'" 64

case "${args[0]:-}" in
deploy)
	[[ ${#args[@]} -eq 3 ]] || die "usage: deploy <env> <tag>" 64
	exec "$SCRIPTS/deploy.sh" "${args[1]}" "${args[2]}"
	;;
backup)
	[[ ${#args[@]} -eq 2 ]] || die "usage: backup <env>" 64
	exec "$SCRIPTS/backup.sh" "${args[1]}"
	;;
*)
	die "rejected command '${args[0]:-}': only 'deploy' and 'backup' are allowed" 64
	;;
esac
