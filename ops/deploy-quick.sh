#!/usr/bin/env bash
# Build without lint, sign with .signing.env, install. The real script is upstream's tools/quick_deploy.sh.
set -euo pipefail
source "$(dirname -- "${BASH_SOURCE[0]}")/env.sh"

exec "${repo_root}/tools/quick_deploy.sh" "$@"
