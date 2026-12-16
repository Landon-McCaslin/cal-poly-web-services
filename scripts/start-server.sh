#!/usr/bin/env bash
set -euo pipefail

# shellcheck source=scripts/local-env.sh
source "$(dirname -- "${BASH_SOURCE[0]}")/local-env.sh"
run_cpws server
