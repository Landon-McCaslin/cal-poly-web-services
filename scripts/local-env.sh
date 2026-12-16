# shellcheck shell=bash
# Shared defaults for the local launchers. Existing environment values take precedence.
CPWS_ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
readonly CPWS_ROOT

export CPWS_DB_PORT="${CPWS_DB_PORT:-3306}"
export CPWS_DB_NAME="${CPWS_DB_NAME:-cpws}"
export CPWS_DB_URL="${CPWS_DB_URL:-jdbc:mysql://127.0.0.1:$CPWS_DB_PORT/$CPWS_DB_NAME}"
export CPWS_DB_USER="${CPWS_DB_USER:-cpws}"
export CPWS_DB_PASSWORD="${CPWS_DB_PASSWORD:-local-cpws-password}"

export CPWS_BIND_ADDRESS="${CPWS_BIND_ADDRESS:-127.0.0.1}"
export CPWS_HOST="${CPWS_HOST:-127.0.0.1}"
export CPWS_PORT="${CPWS_PORT:-8080}"
export CPWS_STORAGE_DIR="${CPWS_STORAGE_DIR:-$CPWS_ROOT/storage}"

export CPWS_MQTT_PORT="${CPWS_MQTT_PORT:-1883}"
export CPWS_MQTT_URI="${CPWS_MQTT_URI:-tcp://127.0.0.1:$CPWS_MQTT_PORT}"
export CPWS_MQTT_REQUEST_TOPIC="${CPWS_MQTT_REQUEST_TOPIC:-cpws/assistant/request}"
export CPWS_MQTT_RESPONSE_TOPIC="${CPWS_MQTT_RESPONSE_TOPIC:-cpws/assistant/response}"
export CPWS_MQTT_RESULT_TOPIC="${CPWS_MQTT_RESULT_TOPIC:-cpws/assistant/tool-result}"

require_command() {
  if ! command -v "$1" >/dev/null; then
    echo "Required command is missing: $1" >&2
    exit 1
  fi
}

is_java_25() {
  local version
  version="$("$1" -version 2>&1)" || return 1
  [[ $version =~ version\ \"25[.\"+-] ]]
}

run_cpws() {
  local java=java mac_java_home jar
  if [[ -n ${CPWS_JAVA_HOME:-} ]]; then
    java="$CPWS_JAVA_HOME/bin/java"
  elif [[ -n ${JAVA_HOME:-} ]] && is_java_25 "$JAVA_HOME/bin/java"; then
    java="$JAVA_HOME/bin/java"
  elif [[ -x /usr/libexec/java_home ]] &&
    mac_java_home="$(/usr/libexec/java_home -F -v 25 2>/dev/null)"; then
    java="$mac_java_home/bin/java"
  fi
  if ! is_java_25 "$java"; then
    echo "JDK 25 is required. Set CPWS_JAVA_HOME to its installation directory." >&2
    exit 1
  fi

  cd -- "$CPWS_ROOT" || exit 1
  jar=target/cpws-1.0-SNAPSHOT.jar
  if [[ ! -f $jar || -n $(find pom.xml src/main -newer "$jar" -print -quit) ]]; then
    require_command mvn
    if [[ $java == */bin/java ]]; then
      export JAVA_HOME="${java%/bin/java}"
    fi
    mvn -q -DskipTests package
  fi
  exec "$java" -jar "$jar" "$@"
}
