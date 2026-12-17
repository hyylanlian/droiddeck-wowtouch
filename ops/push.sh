#!/usr/bin/env bash
# Push HEAD to the fork's branch, wait for the Build APK run, and put its artifact in dist/.
#
# usage: ops/push.sh [--skip-checks] [--no-download] [--wait-timeout SECONDS]
#
# Authentication is gh's and git's own: GH_TOKEN or `gh auth login`, plus the git credential helper. No token is read,
# printed or stored here. Without a working gh the push still happens and the Actions URL is printed instead.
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
        *) echo "usage: ops/push.sh [--skip-checks] [--no-download] [--wait-timeout SECONDS]" >&2; exit 2 ;;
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

remote=${DROIDDECK_PUSH_REMOTE:-mine}
branch=${DROIDDECK_PUSH_BRANCH:-main}
refspec="HEAD:refs/heads/${branch}"

url=$(git -C "${repo_root}" remote get-url "${remote}" 2>/dev/null) ||
    { echo "no git remote named ${remote}; set DROIDDECK_PUSH_REMOTE" >&2; exit 1; }
slug=$(printf '%s\n' "${url}" \
    | sed -e 's#^[a-z]*://##' -e 's#^[^/@]*@##' -e 's#^[^/:]*[/:]##' -e 's#\.git$##' -e 's#/$##')
[[ "${slug}" =~ ^[^/]+/[^/]+$ ]] ||
    { echo "remote ${remote} is not a GitHub repository; set DROIDDECK_PUSH_REMOTE" >&2; exit 1; }

head_sha=$(git -C "${repo_root}" rev-parse HEAD)
# Only a hint for the wait below: an unreachable remote here must not stop the push itself.
remote_sha=$(ops_retry 3 5 git -C "${repo_root}" ls-remote "${remote}" "refs/heads/${branch}" 2>/dev/null | cut -f1 || true)
up_to_date=0
[[ "${remote_sha}" == "${head_sha}" ]] && up_to_date=1

# A dropped connection mid-upload leaves the branch untouched, so pushing again is safe.
ops_retry 5 5 git -C "${repo_root}" push "${remote}" "${refspec}" || exit $?
printf 'pushed %s to %s/%s\n' "${head_sha}" "${remote}" "${branch}"

ops_fetch_ci_apk "${slug}" "${head_sha}" "${up_to_date}" "${wait_timeout}" "${download}" "${work}"
