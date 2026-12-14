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
