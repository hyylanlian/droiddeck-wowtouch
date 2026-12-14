#!/usr/bin/env bash
# Paths every ops/ command shares. Source it; do not run it.
if [[ "${BASH_SOURCE[0]}" == "$0" ]]; then
    echo "source ops/env.sh; do not run it" >&2
    exit 1
fi
set -euo pipefail

ops_root=$(CDPATH= cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_root=$(CDPATH= cd -- "${ops_root}/.." && pwd)

# The SDK is the caller's choice first, then whatever gradle itself reads from local.properties, then Studio's default.
sdk_dir=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
if [[ -z "${sdk_dir}" && -f "${repo_root}/local.properties" ]]; then
    sdk_dir=$(sed -n 's/^[[:space:]]*sdk\.dir[[:space:]]*=[[:space:]]*//p' "${repo_root}/local.properties" \
        | tail -1 | tr -d '\r')
fi
sdk_dir=${sdk_dir:-"${HOME}/Library/Android/sdk"}
export ANDROID_HOME=${ANDROID_HOME:-${sdk_dir}}
export ANDROID_SDK_ROOT=${ANDROID_SDK_ROOT:-${sdk_dir}}

adb_bin=${ADB:-"${sdk_dir}/platform-tools/adb"}

build_tools=
while IFS= read -r dir; do
    [[ -x "${dir}/aapt2" && -x "${dir}/apksigner" && -x "${dir}/zipalign" ]] && { build_tools=${dir}; break; }
done < <(ls -d "${sdk_dir}"/build-tools/* 2>/dev/null | sort -rV)

gradle_bin="${repo_root}/gradlew"

# Where the finished APK is dropped so the phone's Files and Downloads apps see it.
share_dir=${DROIDDECK_SHARE_DIR:-/storage/emulated/0/Download}

# Copy an APK and its digest sidecar into share_dir. A host without that directory only warns: the copy in dist/ stands.
ops_share_apk() {
    local file=$1 name
    name=$(basename -- "${file}")
    if [[ ! -d "${share_dir}" || ! -w "${share_dir}" ]]; then
        printf 'warn: %s is not a writable directory; %s stays in %s\n' \
            "${share_dir}" "${name}" "$(dirname -- "${file}")" >&2
        return 0
    fi
    cp -- "${file}" "${share_dir}/${name}"
    if [[ -f "${file}.sha256" ]]; then
        cp -- "${file}.sha256" "${share_dir}/${name}.sha256"
    fi
    printf 'Copied %s to %s\n' "${name}" "${share_dir}"
    return 0
}

# Networks between here and GitHub drop connections mid-transfer, so every network step retries with a growing delay.
# usage: ops_retry ATTEMPTS FIRST_DELAY_SECONDS COMMAND...
# DROIDDECK_RETRY_ATTEMPTS and DROIDDECK_RETRY_DELAY override the defaults a caller passes.
ops_retry() {
    local attempts=${DROIDDECK_RETRY_ATTEMPTS:-$1} delay=${DROIDDECK_RETRY_DELAY:-$2} status n=1
    shift 2
    while :; do
        if "$@"; then
            return 0
        else
            status=$?
        fi
        ((n < attempts)) || return "${status}"
        printf 'retrying in %ss (attempt %s/%s): %s\n' "${delay}" "${n}" "${attempts}" "$*" >&2
        sleep "${delay}"
        n=$((n + 1))
        delay=$((delay * 2))
    done
}
