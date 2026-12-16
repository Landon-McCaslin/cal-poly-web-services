#!/usr/bin/env bash
set -euo pipefail

# shellcheck source=scripts/local-env.sh
source "$(dirname -- "${BASH_SOURCE[0]}")/local-env.sh"

if ! command -v mosquitto >/dev/null && command -v brew >/dev/null; then
    PATH="$(brew --prefix mosquitto)/sbin:$PATH"
fi
require_command mosquitto
# With no config file, Mosquitto 2.x limits the listener to loopback.
exec mosquitto -p "$CPWS_MQTT_PORT"
