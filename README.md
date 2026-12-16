# cal-poly-web-services

## About

Recreating basic AWS functionality for a server.
Expected functionality includes lambdas, storage and retrieval of files,
encryption, and client-server communications with AI integration.

## Team Members

- Anay Nagar
- Evan Overman
- Landon McCaslin
- Marshall Ramsey

## Run the local stack

Install JDK 25, Maven, Podman, Mosquitto 2.x with its CLI clients, Python 3,
and the Codex CLI. Sign in once with `codex login` for assistant chat.

| Order | Command | What starts |
| --- | --- | --- |
| 1 | `./scripts/start-db.sh` | MySQL in Podman. The script waits until the app user can query the database, then returns. It starts the default Podman machine on macOS if needed. |
| 2 | `./scripts/start-server.sh` | The HTTP server with file transfers and sandboxed JavaScript Lambdas on port 8080. Wait for `Server listening`. |
| 3 | `./scripts/start-mqtt.sh` | A loopback-only Mosquitto broker on port 1883. |
| 4 | `./scripts/start-bridge.sh` | The Codex bridge subscribed to the broker. |
| 5 | `./scripts/start-gui.sh` | The desktop client with the server and MQTT connection fields prefilled. |

Run steps 2–5 in separate terminals. Click **Connect** in the **Server** tab
and in the **CPWS Assistant** window. For file transfers, Lambdas, and history
without chat, start only the database, server, and GUI. To try a Lambda, open
the **Lambda** tab and run `console.log("Hello from CPWS");`.

Each script loads the same local defaults automatically. The Java launchers
build the packaged JAR when needed and use JDK 25. Set `CPWS_JAVA_HOME` if
your JDK 25 is outside the usual Java paths. For a port override, use the same
`CPWS_PORT` in the server and GUI terminals, or the same `CPWS_MQTT_PORT` in the
broker, bridge, and GUI terminals. The database defaults to host port 3306
with the local development credentials in `scripts/local-env.sh`. Set
`CPWS_DB_PORT` in the database, server, and GUI terminals to use a different
port for a new database container. You can select a separate container and data
volume with `CPWS_DB_CONTAINER` and `CPWS_DB_VOLUME`. MySQL initializes the
configured database and credentials the first time it uses a new volume.

Stop the foreground processes with Ctrl+C or close the GUI. Run
`podman stop cpws-mysql` to stop MySQL while keeping its named data volume.

## File transfers

Requires JDK 25, Maven, and MySQL 8.0+. Files are stored on disk. MySQL stores
access logs and optional per-file permissions. The existing endpoints remain:

- `PUT /fileUpload/<relative-path>` uploads or replaces a file.
- `GET /fileDownload/<relative-path>` returns the exact file bytes.

Nested paths, binary files, and empty files are supported. Missing files return
404, denied access returns 403, and oversized files return 413. The Java client
throws `IOException` for failed transfers and correctly escapes filenames.

### Start a local database with Podman manually

```sh
podman machine start
podman run -d --name cpws-mysql \
  -p 127.0.0.1:3306:3306 \
  -e MYSQL_ROOT_PASSWORD=local-root-password \
  -e MYSQL_DATABASE=cpws \
  -e MYSQL_USER=cpws \
  -e MYSQL_PASSWORD=local-cpws-password \
  -v cpws-mysql-data:/var/lib/mysql \
  docker.io/library/mysql:8.4
```

These example passwords are for local development. Wait for MySQL to report
`ready for connections` in `podman logs cpws-mysql`. For an existing MySQL server,
create a database and application user instead. The application creates its two
tables on startup using `src/main/resources/db/schema.sql`; the user needs
`CREATE`, `SELECT`, `INSERT`, and `UPDATE` privileges on the database.

### Build and run

```sh
mvn package
export CPWS_DB_URL='jdbc:mysql://localhost:3306/cpws'
export CPWS_DB_USER=cpws
export CPWS_DB_PASSWORD=local-cpws-password
java -jar target/cpws-1.0-SNAPSHOT.jar server
```

Maven discovers an installed JDK 25 for compilation, tests, and
`mvn compile exec:java`, which starts the GUI. When running the JAR directly
use the Java 25 executable.

Run transfers in another terminal:

```sh
java -jar target/cpws-1.0-SNAPSHOT.jar upload ./example.txt documents/example.txt
java -jar target/cpws-1.0-SNAPSHOT.jar download documents/example.txt ./downloaded.txt

# The same requests work without the Java client:
curl --fail --upload-file ./example.txt http://localhost:8080/fileUpload/documents/example.txt
curl --fail --output ./downloaded.txt http://localhost:8080/fileDownload/documents/example.txt
```

Downloads overwrite the supplied local file after a successful response; its
parent directory must already exist. The CLI uses the existing `Communicator`
and `FileRequestHandler` flow.

### GUI tutorial

Start the CPWS server using the setup above, then open a second terminal and launch
the desktop GUI:

```sh
mvn compile exec:java
# Or, after packaging:
java -jar target/cpws-1.0-SNAPSHOT.jar
```

1. In **Server**, enter the server host and port (defaults: `localhost` and
  `8080`), choose HTTP or HTTPS, and select **Connect**. If the server requires
  a bearer token, set `CPWS_TOKEN` before launching the GUI. The first request
  confirms the server is reachable.
2. In **Files**, enter a relative remote path such as `documents/notes.txt`.
  Select **Upload** to choose a local file or **Download** to choose a local
  destination. Confirm replacement when prompted. The GUI transfers one named
  file at a time; it does not browse remote directories. Leave **File password**
  blank for plaintext files, or enter the password for an encrypted file.
3. In **Lambda**, enter JavaScript and select **Run** (or press Ctrl+Enter).
  For example: `console.log("Hello from CPWS");`. Output and the return code
  appear in the console. Lambdas run on the connected server in the GraalVM
  sandbox; source is limited to 64 KiB.
4. In **History**, select **Refresh** to query the audit log using the
  `CPWS_DB_*` settings of the GUI process. Recent transfers from the current
  GUI session are shown separately above the database records.
5. The **AI assistant** opens in a separate window. Click either window to
  switch focus. The **AI assistant** button shows or hides the assistant window.
  The assistant connects to an MQTT broker
  and a separate agent bridge. Start them with `./scripts/start-mqtt.sh`
  and `./scripts/start-bridge.sh`. Click **Connect** in the assistant window with
   `tcp://localhost:1883` and the default topics. Codex can propose actions using
   the tools advertised by the GUI. Approve an action in the GUI to run it and
   share the result with Codex. For file access logs, the GUI uses its own
   `CPWS_DB_*` settings, just as it does for **History → Refresh**.

   Other bridges can implement the JSON contract in `AssistantProtocol`. The
   default topics are `cpws/assistant/request`, `cpws/assistant/response`, and
   `cpws/assistant/tool-result`. Set `CPWS_MQTT_URI`, `CPWS_MQTT_USERNAME`, and
   `CPWS_MQTT_PASSWORD` before starting the GUI to configure the broker. Remote
   brokers require `ssl://` or `wss://`. If a bridge proposes server, file,
   Lambda, or history actions, review and approve or decline each one. The GUI
   keeps broker credentials, bearer tokens, and file passwords out of chat context.

| Environment variable | Default | Purpose |
| --- | --- | --- |
| `CPWS_DB_URL` | `jdbc:mysql://localhost:3306/cpws` | Server's database |
| `CPWS_DB_USER` | `cpws` | Database username |
| `CPWS_DB_PASSWORD` | Required | Database password |
| `CPWS_STORAGE_DIR` | `storage` | Directory containing uploaded files |
| `CPWS_BIND_ADDRESS` | `localhost` | Server listen address |
| `CPWS_HOST` | `localhost` | Client's server address |
| `CPWS_PORT` | `8080` | Server and client port |
| `CPWS_MAX_FILE_BYTES` | `10485760` (10 MiB) | Upload and download limit |
| `CPWS_REQUIRE_AUTH` | `false` | Require per-file permissions |
| `CPWS_TOKEN` | Unset | Client's bearer token |
| `CPWS_FILE_PASSWORD` | Unset | Client's password for an encrypted file |
| `CPWS_HTTPS` | `false` | Connect the client to an HTTPS endpoint |

This is a bounded, in-memory transfer implementation. Use a server-managed
storage directory; other local processes must not modify its contents while the
server is running. Path traversal and symbolic links are rejected. Uploads are
published with an atomic rename, so readers see a complete file. The default
listen address is local-only. For remote use, configure the bind address and put
HTTPS in front of the server before sending bearer tokens or file passwords over
a network. Set `CPWS_HTTPS=true` and point `CPWS_HOST` and `CPWS_PORT` at that endpoint.

### Optional server-side encryption

Set `CPWS_FILE_PASSWORD` on the client to encrypt an upload. Use the same
password to download or replace that file. Missing or incorrect passwords
return 403. If bearer-token authorization is enabled, both the password and the
appropriate grant are required. Uploads without a file password are stored as
uploaded. Supplying a password when replacing a plaintext file enables encryption.

```sh
# Enter the file password without displaying it or putting it in shell history.
read -r -s CPWS_FILE_PASSWORD
export CPWS_FILE_PASSWORD
java -jar target/cpws-1.0-SNAPSHOT.jar upload ./example.txt documents/example.txt
java -jar target/cpws-1.0-SNAPSHOT.jar download documents/example.txt ./downloaded.txt
unset CPWS_FILE_PASSWORD
```

HTTP clients send `X-CPWS-File-Password` with the unpadded base64url encoding of
the password's UTF-8 bytes (1 to 1024 bytes). Keep this header out of proxy logs.
The server uses salted PBKDF2-HMAC-SHA-256 and HKDF-SHA-256 to derive separate
keys for AES-256-GCM and HMAC password verification. Each encrypted upload
gets a fresh salt and nonce. The transfer limit and audit byte counts refer to
the original file bytes.

Encrypted storage requires filesystem support for user extended attributes.
Preserve them in backups and restores because they contain the salt, nonce
and password verifier required to recover the file. Keep a copy of the file
password because there is no server-side password recovery.

### Optional authorization

By default, requests are logged and allowed without a token. Set
`CPWS_REQUIRE_AUTH=true` before starting the server to require an exact filename
and token grant for each upload or download. No grant means denied access.
Permissions can be changed in MySQL without restarting the server.
With authorization enabled, paths must use NFC-normalized Unicode and match the
stored filename's capitalization exactly, including parent directories. This
keeps distinct permission names from aliasing the same file on macOS.

Generate a random token (`openssl rand -hex 32`) and give its value to the client
as `CPWS_TOKEN`. Store only its SHA-256 hash in MySQL. For example, in a MySQL
session using your actual token:

```sql
INSERT INTO file_access_permissions
    (file_path, token_hash, can_upload, can_download)
VALUES ('documents/example.txt', SHA2('replace-with-your-random-token', 256), TRUE, TRUE);
```

A token can have many rows, each granting access to one relative path. Set
`can_upload=FALSE` for read-only access or delete its row to revoke access. HTTP
clients send `Authorization: Bearer <token>`. Raw tokens are never stored in the
application's access logs.

### Access logs

```sql
SELECT file_path, operation, remote_address, status_code, byte_count,
       started_at, completed_at
FROM file_access_log
ORDER BY id DESC
LIMIT 50;
```

Each request reaching the storage handler creates a durable pending row before
checking permissions or accessing files, then records its outcome. Denied,
missing, invalid-path, and storage failures are included. HTTP-level rejections
such as wrong methods, malformed headers, and oversized request bodies do not
reach storage and are not recorded in this table. Download success records that
the server read the file, not that the client received every byte.

If MySQL is unavailable, transfers fail with 503. A failure creating the pending
record prevents file access. If the final database update fails after an upload
was saved, the upload can exist despite the 503 response; the pending record
keeps evidence of that attempt. Disk and database changes are not one transaction.

### Tests

```sh
mvn test
```

This runs disk storage and real HTTP tests. To include the MySQL tests, point the
following variables at a development/test database (the test user also needs
`DELETE` privileges):

```sh
export CPWS_TEST_DB_URL='jdbc:mysql://localhost:3306/cpws'
export CPWS_TEST_DB_USER=cpws
export CPWS_TEST_DB_PASSWORD=local-cpws-password
mvn test
```

The MySQL tests verify audit persistence, permission checks, and an authenticated
HTTP upload/download roundtrip. Test rows use unique path prefixes and are
removed afterward. Without `CPWS_TEST_DB_URL`, those three tests are skipped.

## JavaScript execution

`Communicator.runLambda(source)` submits UTF-8 JavaScript to `PUT /runLambda`
and returns a `LambdaResult` containing console output (stdout and stderr) and
an execution code:

| Code | Meaning |
| --- | --- |
| 0 | Success |
| 1 | JavaScript syntax/runtime error or denied access |
| 2 | Resource limit exceeded; the message identifies the limit |
| 3 | Sandbox failure; details are logged on the server |
| 4 | Invalid snippet: blank source or source exceeding 64 KiB |

After starting the server, submit a local script with the CLI:

```sh
printf "console.log('Hello, world');\n" > hello.txt
java -jar target/cpws-1.0-SNAPSHOT.jar run hello.txt
```

The CLI reads a bounded amount of source, submits it to the server, and displays
the output. A successful script without console output displays
`Execution succeeded.`. Failures are printed to stderr; the command exits with
0 on success or 1 for a rejected submission, script failure, or network error.

The server validates source before execution. It reads at most 65,537 body bytes
to enforce the 64 KiB (65,536 UTF-8 byte) limit, including for chunked requests.
Validation failures return HTTP 400 or 413 with a serialized failure result;
the Java client returns that result so callers can display the message.

Output produced before a script fails is preserved. Each request gets its own
GraalVM sandbox, with a one-second CPU time limit and bounded memory/output.
Scripts cannot access Java host classes, files, networks, or processes.
Fatal JVM/native crashes are outside this in-process sandbox's protection.
Submitting a snippet executes it immediately; it does not store the source.

The lambda endpoint uses the same server, host, port and optional HTTPS settings
as file transfers. Storage permissions and file passwords apply to the file
endpoints; the lambda endpoint does not use file permissions. Keep the server
local or behind appropriate access controls for remote deployment.

Use Java 25 and run `mvn test`. JavaScript unit and real HTTP tests run without
MySQL. When launching on a class path, include
`--enable-native-access=ALL-UNNAMED` in the Java VM options; the packaged JAR
already declares native access in its manifest.

### Design Patterns
Communication uses a strategy pattern for mocking via the `LambdaRequestHandler` and `FileRequestHandler` interfaces.
