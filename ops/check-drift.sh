#!/usr/bin/env bash
# Fails when this fork differs from upstream outside the paths .github/wowtouch-allowlist.txt names.
#
# This project exists to add the ForeverGo WoW touch stack to DroidDeck, and upstream DroidDeck is developed quickly,
# so every edit to their code is a merge conflict waiting to happen. The guard keeps the diff small enough to merge.
set -euo pipefail

repo_root=$(CDPATH= cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)
base_file="${repo_root}/.github/upstream-base.txt"
allow_file="${repo_root}/.github/wowtouch-allowlist.txt"

base=$(tr -d '[:space:]' < "${base_file}")
[[ -n "${base}" ]] || { echo "${base_file} names no upstream commit" >&2; exit 2; }
git -C "${repo_root}" rev-parse --verify --quiet "${base}^{commit}" >/dev/null ||
    { echo "upstream base ${base} is not in this clone; fetch it before running the guard" >&2; exit 2; }

allowed() {
    local path=$1 pattern
    while IFS= read -r pattern; do
        [[ -z "${pattern}" || "${pattern}" == \#* ]] && continue
        # shellcheck disable=SC2254 # the allowlist entries are globs on purpose
        case "${path}" in ${pattern}) return 0 ;; esac
    done < "${allow_file}"
    return 1
}

outside=()
while IFS= read -r path; do
    [[ -z "${path}" ]] && continue
    allowed "${path}" || outside+=("${path}")
done < <(git -C "${repo_root}" diff --name-only "${base}" -- . | LC_ALL=C sort)

if ((${#outside[@]})); then
    echo "This fork changes ${#outside[@]} path(s) outside the WoW touch allowlist:" >&2
    printf '  %s\n' "${outside[@]}" >&2
    echo >&2
    echo "Revert them, or move the change into app/src/main/java/com/droiddeck/wowtouch, or add the path to" >&2
    echo ".github/wowtouch-allowlist.txt with the reason it cannot live there." >&2
    exit 1
fi

echo "Drift stays inside the WoW touch allowlist."
