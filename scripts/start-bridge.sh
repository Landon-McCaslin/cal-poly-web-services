#!/usr/bin/env bash
set -euo pipefail

# shellcheck source=scripts/local-env.sh
source "$(dirname -- "${BASH_SOURCE[0]}")/local-env.sh"
require_command python3
exec python3 "$CPWS_ROOT/scripts/codex_mqtt_bridge.py"
