#!/usr/bin/env bash
# Check what the ops/ commands need. One line per check; exits 1 when any check printed FAIL.
#
# usage: ops/doctor.sh
set -euo pipefail
source "$(dirname -- "${BASH_SOURCE[0]}")/env.sh"

failures=0
ok() { printf 'ok: %s\n' "$1"; }
warn() { printf 'warn: %s — %s\n' "$1" "$2"; }
fail() {
    printf 'FAIL: %s — %s\n' "$1" "$2"
    failures=$((failures + 1))
}

java_version=$(java -version 2>&1 | head -1 || true)
if [[ "${java_version}" == *'"17.'* ]]; then
    ok "java 17 (${java_version})"
else
    fail "java 17" "set JAVA_HOME to a JDK 17, which gradlew needs; ${java_version:-no java on PATH}"
fi

if [[ -x "${adb_bin}" ]]; then
    ok "adb at ${adb_bin}"
else
    fail "adb at ${adb_bin}" "set ANDROID_HOME to your SDK, or ADB to an adb binary"
fi

if [[ -n "${build_tools}" ]]; then
    ok "build-tools ${build_tools} (aapt2, apksigner, zipalign)"
else
    fail "build-tools with aapt2, apksigner and zipalign under ${sdk_dir}/build-tools" \
        "install the SDK build-tools with sdkmanager"
fi

ndk=$(ls -d "${sdk_dir}"/ndk/* 2>/dev/null | head -1 || true)
if [[ -n "${ndk}" ]]; then
    ok "ndk ${ndk}"
else
    warn "ndk under ${sdk_dir}/ndk" "install the NDK with sdkmanager; only ops/build.sh needs it"
fi

if docker info >/dev/null 2>&1; then
    ok "docker"
else
    warn "docker" "start it, or use ops/deploy-quick.sh; only ops/build.sh needs it"
fi

if gh auth status >/dev/null 2>&1; then
    ok "gh authenticated"
else
    warn "gh authenticated" "gh auth login or GH_TOKEN; ops/push-gitea.sh requires it, ops/push.sh pushes but cannot wait for CI without it"
fi

gitea_remote=${DROIDDECK_GITEA_REMOTE:-gitea}
if git -C "${repo_root}" remote get-url "${gitea_remote}" >/dev/null 2>&1; then
    if command -v systemctl >/dev/null 2>&1 && systemctl is-active --quiet gitea 2>/dev/null; then
        ok "gitea service"
    else
        warn "gitea service" "systemctl start gitea; only ops/push-gitea.sh needs it"
    fi
    forward_url=${DROIDDECK_GITEA_FORWARD_URL:-http://127.0.0.1:3100}
    if curl -fsS --max-time 5 "${forward_url}/status" >/dev/null 2>&1; then
        ok "gitea forwarder at ${forward_url}"
    else
        warn "gitea forwarder at ${forward_url}" "systemctl start gitea-forward; only ops/push-gitea.sh needs it"
    fi
fi

for tool in python3 zstd unzip curl; do
    if command -v "${tool}" >/dev/null 2>&1; then
        ok "on PATH: ${tool}"
    else
        fail "on PATH: ${tool}" "install ${tool}"
    fi
done

submodules=$(git -C "${repo_root}" submodule status --recursive tools/syncthing/syncthing-android 2>&1) ||
    submodules="-"
if printf '%s\n' "${submodules}" | grep -q '^-'; then
    warn "submodule tools/syncthing/syncthing-android" "git submodule update --init --recursive"
else
    ok "submodule tools/syncthing/syncthing-android"
fi

if drift=$(bash "${ops_root}/check-drift.sh" 2>&1); then
    ok "drift guard: ${drift}"
else
    printf '%s\n' "${drift}" >&2
    fail "drift guard" "revert the paths it lists or allowlist them; see docs/development/upstream-sync.md"
fi

((failures == 0)) || { printf '%s check(s) failed\n' "${failures}" >&2; exit 1; }
