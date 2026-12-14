#!/usr/bin/env bash
# Push HEAD to the fork's branch, wait for the Build APK run, and put its artifact in dist/.
#
# usage: ops/push.sh [--skip-checks] [--no-download] [--wait-timeout SECONDS]
#
# Authentication is gh's and git's own: GH_TOKEN or `gh auth login`, plus the git credential helper. No token is read,
# printed or stored here. Without a working gh the push still happens and the Actions URL is printed instead.
set -euo pipefail
source "$(dirname -- "${BASH_SOURCE[0]}")/env.sh"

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

workflow_url="https://github.com/${slug}/actions/workflows/build.yml"
release_url="https://github.com/${slug}/releases/tag/wowtouch-apk"
if ! gh auth status >/dev/null 2>&1; then
    echo "gh is not authenticated; the Build APK run will follow the push at ${workflow_url}"
    exit 0
fi

# The run's overall conclusion is a failure in this fork (the sign and packs jobs lack their secrets), so the wait stops
# when a run for this commit exists, and success is decided on the Compile APK job alone (below).
started=$(date +%s)
while :; do
    runs=$(ops_retry 3 5 gh run list --repo "${slug}" --workflow build.yml --limit 20 \
        --json databaseId,headSha,status,conclusion \
        --jq ".[] | select(.headSha == \"${head_sha}\") | [(.databaseId | tostring), .status, .conclusion] | @tsv" \
        || true)
    run_line=${runs%%$'\n'*}
    now=$(date +%s)
    if [[ -n "${run_line}" ]]; then
        IFS=$'\t' read -r run_id status conclusion <<< "${run_line}"
        [[ "${status}" == "completed" ]] && break
    elif ((now - started >= 90)) && ((!up_to_date)); then
        echo "no Build APK run for ${head_sha} after 90s; see ${workflow_url}" >&2
        exit 1
    fi
    if ((now - started >= wait_timeout)); then
        if [[ -n "${run_line}" ]]; then
            echo "run https://github.com/${slug}/actions/runs/${run_id} did not finish within ${wait_timeout}s" >&2
        else
            echo "no Build APK run for ${head_sha}; see ${workflow_url}" >&2
        fi
        exit 1
    fi
    sleep 15
done

jobs=$(ops_retry 4 5 gh run view "${run_id}" --repo "${slug}" --json jobs \
    --jq '.jobs[] | [.name, .conclusion] | @tsv')
compile=$(printf '%s\n' "${jobs}" | awk -F'\t' '$1 == "Compile APK" { print $2; exit }')
if [[ "${compile}" != "success" ]]; then
    printf '%s\n' "${jobs}" | awk -F'\t' '{ printf "%s: %s\n", $1, $2 }' >&2
    gh run view "${run_id}" --repo "${slug}" --log-failed >&2 || true
    echo "Compile APK concluded ${compile:-missing} on run https://github.com/${slug}/actions/runs/${run_id}" >&2
    exit 1
fi

if ((!download)); then
    echo "run https://github.com/${slug}/actions/runs/${run_id} succeeded"
    exit 0
fi

mkdir -p "${work}/artifact"
mirror=${DROIDDECK_GITHUB_MIRROR:-https://gh-proxy.com/}
publish_wait=${DROIDDECK_PUBLISH_WAIT:-90}
apk=

# The artifact ZIP is only reachable through api.github.com, which is slow from this network. The Publish workflow copies
# the same APK to the wowtouch-apk release, whose public URL the mirror serves; the copy is accepted only when the APK
# inside names this commit, so a stale release cannot pass for this run's build.
if [[ -n "${mirror}" ]]; then
    published=
    waited=0
    while :; do
        published=$(ops_retry 3 5 gh run list --repo "${slug}" --workflow wowtouch-apk.yml --limit 20 \
            --json headSha,status,conclusion \
            --jq ".[] | select(.headSha == \"${head_sha}\") | \"\(.status) \(.conclusion)\"" || true)
        [[ "${published}" == *"completed"* ]] && break
        if ((waited >= publish_wait)); then break; fi
        sleep 15
        waited=$((waited + 15))
    done
    if [[ "${published}" == *"completed success"* ]]; then
        asset=$(ops_retry 3 5 gh release view wowtouch-apk --repo "${slug}" --json assets --jq '.assets[0].name' || true)
        if [[ -n "${asset}" ]]; then
            mirror_url="${mirror}https://github.com/${slug}/releases/download/wowtouch-apk/${asset}"
            if ops_retry 5 10 curl -fsSL --connect-timeout 20 -o "${work}/artifact/${asset}.part" "${mirror_url}" &&
                mv "${work}/artifact/${asset}.part" "${work}/artifact/${asset}"; then
                revision=$(unzip -p "${work}/artifact/${asset}" META-INF/version-control-info.textproto 2>/dev/null |
                    sed -n 's/.*revision: "\([0-9a-f]*\)".*/\1/p' | head -1 || true)
                if [[ "${revision}" == "${head_sha}" ]]; then
                    apk="${work}/artifact/${asset}"
                    printf 'downloaded %s through %s\n' "${asset}" "${mirror}"
                else
                    printf 'release asset %s is built from %s, not %s; using the run artifact instead\n' \
                        "${asset}" "${revision:-unknown}" "${head_sha}" >&2
                    rm -f "${work}/artifact/${asset}"
                fi
            fi
        fi
    fi
fi

if [[ -z "${apk}" ]]; then
    ops_retry 5 10 gh run download "${run_id}" --repo "${slug}" -n droiddeck-apk -D "${work}/artifact"
    apk=$(find "${work}/artifact" -name '*.apk' -type f | head -1 || true)
fi
if [[ -z "${apk}" ]]; then
    echo "no APK in the droiddeck-apk artifact of run ${run_id}; download it from ${release_url} or ${mirror}${release_url}" >&2
    exit 1
fi

version=$(sed -n 's/^[[:space:]]*versionName "\(.*\)"/\1/p' "${repo_root}/app/build.gradle" | head -1)
[[ -n "${version}" ]] || { echo "no versionName in app/build.gradle" >&2; exit 1; }
sha7=$(git -C "${repo_root}" rev-parse --short=7 HEAD)

mkdir -p "${repo_root}/dist"
out="${repo_root}/dist/DroidDeck-v${version}-wowtouch-${sha7}-ci.apk"
cp "${apk}" "${out}"
digest=$(sha256sum "${out}" | cut -d' ' -f1)
printf '%s\n' "${digest}" > "${out}.sha256"

printf 'Wrote %s\nsha256 %s\n%s\n' "${out}" "${digest}" "${release_url}"
ops_share_apk "${out}"
