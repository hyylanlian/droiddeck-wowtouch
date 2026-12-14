#!/usr/bin/env bash
# Install an APK on the reserved device.
#
# usage: ops/deploy.sh [APK]
#
# The default APK is the release build in app/build/outputs/apk/release/. Device resolution is tools/adb_device.py, the
# same resolver droiddeckctl uses, so ADB_SERIAL and ANDROID_SERIAL pick the device and a lease still applies.
set -euo pipefail
source "$(dirname -- "${BASH_SOURCE[0]}")/env.sh"

apk=${1:-"${repo_root}/app/build/outputs/apk/release/app-release.apk"}
package=${DROIDDECK_PACKAGE:-com.droiddeck.launcher}

if [[ ! -x "${adb_bin}" ]]; then
    echo "adb not found at ${adb_bin}; set ADB or ANDROID_HOME." >&2
    exit 1
fi
if [[ ! -f "${apk}" ]]; then
    echo "APK not found at ${apk}; run ops/build.sh or ops/release.sh first." >&2
    exit 1
fi

if ! serial=$(python3 "${repo_root}/tools/adb_device.py" --adb "${adb_bin}") || [[ -z "${serial}" ]]; then
    echo "no device: set ADB_SERIAL or connect one (see docs/device-reservations.md)." >&2
    exit 1
fi

python3 "${repo_root}/tools/droiddeckctl" --adb "${adb_bin}" --serial "${serial}" install "${apk}"
installed_path=$("${adb_bin}" -s "${serial}" shell pm path "${package}" | tr -d '\r')
printf 'Installed on %s: %s\n' "${serial}" "${installed_path}"
