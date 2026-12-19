#!/usr/bin/env bash
# Push HEAD to the local Gitea remote, wait for Gitea's webhook forwarder to update GitHub,
# then wait for the Build APK run and put its artifact in dist/.
# The Gitea remote and forwarder are documented under "Local Gitea" in ops/README.md.
#
# usage: ops/push-gitea.sh [--skip-checks] [--no-download] [--wait-timeout SECONDS]
set -euo pipefail
source "$(dirname -- "${BASH_SOURCE[0]}")/env.sh"
source "${ops_root}/ci.sh"

skip_checks=0
download=1
wait_timeout=2400
while (($#)); do
    case $1 in
        --skip-checks) skip_checks=1 ;;
        --no-download) download=0 ;;
        --wait-timeout)
            [[ $# -ge 2 && $2 =~ ^[0-9]+$ ]] || { echo "--wait-timeout needs SECONDS" >&2; exit 2; }
            wait_timeout=$2
            shift
            ;;
        *) echo "usage: ops/push-gitea.sh [--skip-checks] [--no-download] [--wait-timeout SECONDS]" >&2; exit 2 ;;
    esac
    shift
done

work=$(mktemp -d)
trap 'rm -rf "${work}"' EXIT

git -C "${repo_root}" rev-parse --is-inside-work-tree >/dev/null 2>&1 ||
    { echo "${repo_root} is not a git work tree" >&2; exit 1; }

dirty=$(git -C "${repo_root}" status --porcelain)
if [[ -n "${dirty}" ]]; then
    echo "working tree is dirty; commit first (git add … && git commit):" >&2
    printf '%s\n' "${dirty}" >&2
    exit 1
fi

if ((!skip_checks)); then
    bash "${ops_root}/check-drift.sh" || exit 1
fi

if ! ops_retry 5 5 gh auth status >/dev/null 2>&1; then
    echo "gh is not authenticated; run gh auth login (see ops/README.md)" >&2
    exit 1
fi

gitea_remote=${DROIDDECK_GITEA_REMOTE:-gitea}
github_remote=${DROIDDECK_GITHUB_REMOTE:-mine}
branch=${DROIDDECK_PUSH_BRANCH:-main}
refspec="HEAD:refs/heads/${branch}"

git -C "${repo_root}" remote get-url "${gitea_remote}" >/dev/null 2>&1 ||
    { echo "no git remote named ${gitea_remote}; see ops/README.md for the local Gitea setup" >&2; exit 1; }

url=$(git -C "${repo_root}" remote get-url "${github_remote}" 2>/dev/null) ||
    { echo "no git remote named ${github_remote}; set DROIDDECK_GITHUB_REMOTE" >&2; exit 1; }
slug=$(printf '%s\n' "${url}" \
    | sed -e 's#^[a-z]*://##' -e 's#^[^/@]*@##' -e 's#^[^/:]*[/:]##' -e 's#\.git$##' -e 's#/$##')
[[ "${slug}" =~ ^[^/]+/[^/]+$ ]] ||
    { echo "remote ${github_remote} is not a GitHub repository; set DROIDDECK_GITHUB_REMOTE" >&2; exit 1; }

head_sha=$(git -C "${repo_root}" rev-parse HEAD)
up_to_date=0
remote_sha=$(ops_retry 3 5 git -C "${repo_root}" ls-remote "${github_remote}" "refs/heads/${branch}" 2>/dev/null | cut -f1 || true)
[[ "${remote_sha}" == "${head_sha}" ]] && up_to_date=1

ops_retry 5 5 git -C "${repo_root}" push "${gitea_remote}" "${refspec}" || exit $?
printf 'pushed %s to %s/%s\n' "${head_sha}" "${gitea_remote}" "${branch}"

if ((!up_to_date)); then
    forward_url=${DROIDDECK_GITEA_FORWARD_URL:-http://127.0.0.1:3100}
    forward_timeout=${DROIDDECK_FORWARD_TIMEOUT:-300}
    started=$(date +%s)
    ticks=0
    while :; do
        now=$(date +%s)
        status=$(curl -fsS --max-time 5 "${forward_url}/status" 2>/dev/null || true)
        last_pushed=
        if [[ -n "${status}" ]]; then
            last_pushed=$(printf '%s' "${status}" | python3 -c 'import json, sys; print(json.load(sys.stdin).get("last_pushed") or "")' 2>/dev/null || true)
        fi
        if [[ "${last_pushed}" == "${head_sha}" ]]; then
            printf 'Gitea pushed %s to %s/%s\n' "${head_sha}" "${github_remote}" "${branch}"
            break
        fi
        # A forwarder restart forgets last_pushed; check GitHub and re-queue /sync every 30 s.
        if ((ticks % 3 == 0)); then
            mirror_sha=$(git -C "${repo_root}" ls-remote "${github_remote}" "refs/heads/${branch}" 2>/dev/null | cut -f1 || true)
            if [[ "${mirror_sha}" == "${head_sha}" ]]; then
                printf 'Gitea pushed %s to %s/%s\n' "${head_sha}" "${github_remote}" "${branch}"
                break
            fi
            ops_retry 1 5 curl -fsS -X POST "${forward_url}/sync" -o /dev/null 2>/dev/null || true
        fi
        ticks=$((ticks + 1))
        if ((now - started >= forward_timeout)); then
            echo "Gitea did not push ${head_sha} to ${github_remote}/${branch} within ${forward_timeout}s; check: journalctl -u gitea-forward -n 50" >&2
            exit 1
        fi
        sleep 10
    done
fi

ops_fetch_ci_apk "${slug}" "${head_sha}" "${up_to_date}" "${wait_timeout}" "${download}" "${work}" 1
