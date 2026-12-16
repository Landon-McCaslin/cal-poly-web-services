#!/usr/bin/env bash
set -euo pipefail

# shellcheck source=scripts/local-env.sh
source "$(dirname -- "${BASH_SOURCE[0]}")/local-env.sh"
require_command podman

if [[ $(uname -s) == Darwin ]] && ! podman info >/dev/null 2>&1; then
    if podman machine inspect >/dev/null 2>&1; then
        podman machine start
    else
        podman machine init --now
    fi
fi

container="${CPWS_DB_CONTAINER:-cpws-mysql}"
volume="${CPWS_DB_VOLUME:-cpws-mysql-data}"
if podman container exists "$container"; then
    if [[ $(podman container inspect --format '{{.State.Running}}' "$container") != true ]]; then
        podman start "$container" >/dev/null
    fi
else
    export MYSQL_ROOT_PASSWORD="${CPWS_DB_ROOT_PASSWORD:-local-root-password}"
    export MYSQL_DATABASE="$CPWS_DB_NAME" MYSQL_USER="$CPWS_DB_USER" MYSQL_PASSWORD="$CPWS_DB_PASSWORD"
    podman run --detach --name "$container" \
        --publish "127.0.0.1:$CPWS_DB_PORT:3306" \
        --volume "$volume:/var/lib/mysql" \
        --env MYSQL_ROOT_PASSWORD --env MYSQL_DATABASE --env MYSQL_USER --env MYSQL_PASSWORD \
        docker.io/library/mysql:8.4 >/dev/null
fi

mapping="$(podman port "$container" 3306/tcp)"
if [[ $mapping != "127.0.0.1:$CPWS_DB_PORT" ]]; then
    echo "MySQL container $container maps port 3306 to $mapping; expected 127.0.0.1:$CPWS_DB_PORT." >&2
    exit 1
fi

echo "Waiting for MySQL in $container..."
export MYSQL_PWD="$CPWS_DB_PASSWORD"
for ((attempt = 0; attempt < 90; attempt++)); do
    if [[ $(podman container inspect --format '{{.State.Running}}' "$container") != true ]]; then
        echo "MySQL stopped. Check: podman logs $container" >&2
        exit 1
    fi
    if podman exec --env MYSQL_PWD "$container" mysql --protocol=TCP --host=127.0.0.1 \
            --user="$CPWS_DB_USER" --database="$CPWS_DB_NAME" --execute='SELECT 1' >/dev/null 2>&1; then
        echo "MySQL is ready in $container at $mapping."
        exit 0
    fi
    sleep 2
done

echo "MySQL did not become ready. Check the configured credentials and run: podman logs $container" >&2
exit 1
