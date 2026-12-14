#!/usr/bin/env bash
# Full runtime and Gradle build. The real script is upstream's tools/build_local.sh; this is the documented entry point.
set -euo pipefail
source "$(dirname -- "${BASH_SOURCE[0]}")/env.sh"

exec "${repo_root}/tools/build_local.sh" "$@"
