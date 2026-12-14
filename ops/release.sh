#!/usr/bin/env bash
# Copy the release APK into dist/ as DroidDeck-v<version>-wowtouch-<sha7>.apk, with its digest beside it.
#
# usage: ops/release.sh [--skip-build]
#
# Set DROIDDECK_APK to package an APK that is not the default app/build/outputs/apk/release/app-release.apk.
set -euo pipefail
source "$(dirname -- "${BASH_SOURCE[0]}")/env.sh"

skip_build=0
while (($#)); do
    case $1 in
        --skip-build) skip_build=1 ;;
        *) echo "usage: ops/release.sh [--skip-build]" >&2; exit 2 ;;
    esac
    shift
done

if ((!skip_build)); then
    bash "${ops_root}/build.sh"
fi

apk=${DROIDDECK_APK:-"${repo_root}/app/build/outputs/apk/release/app-release.apk"}
if [[ ! -f "${apk}" ]]; then
    echo "APK not found at ${apk}; run ops/build.sh first." >&2
    exit 1
fi

version=$(sed -n 's/^[[:space:]]*versionName "\(.*\)"/\1/p' "${repo_root}/app/build.gradle" | head -1)
[[ -n "${version}" ]] || { echo "no versionName in app/build.gradle" >&2; exit 1; }
sha7=$(git -C "${repo_root}" rev-parse --short=7 HEAD)

mkdir -p "${repo_root}/dist"
out="${repo_root}/dist/DroidDeck-v${version}-wowtouch-${sha7}.apk"
cp "${apk}" "${out}"
digest=$(sha256sum "${out}" | cut -d' ' -f1)
printf '%s\n' "${digest}" > "${out}.sha256"

printf 'Wrote %s\nsha256 %s\n' "${out}" "${digest}"
ops_share_apk "${out}"
