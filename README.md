# cal-poly-web-services

CPWS is a desktop client and server for file transfers, password-protected
storage, and sandboxed JavaScript Lambdas.

## Team Members

- Anay Nagar
- Landon McCaslin
- Evan Overman
- Marshal Ramsey

## URLS

- [Release](https://github.com/Landon-McCaslin/cal-poly-web-services/releases/tag/release)
- [Project](https://github.com/users/Landon-McCaslin/projects/1)

## Use the desktop client

1. In **Server**, select **Connect**. The local server uses HTTP at
   `127.0.0.1:8080`. If your server requires a bearer token, set `CPWS_TOKEN`
   before launching the client.
2. In **Files**, enter a relative remote path such as `documents/example.txt`.
   Select **Upload** to send a local file or **Download** to save a copy.
   To download or replace an encrypted file, enter its original **File password**.
3. In **Lambda**, enter `console.log("Hello from CPWS");` and select **Run**.
4. In **History**, select **Refresh** to view file transfer activity.

## Start the local server and client

Install JDK 25 and Maven, and start Docker Desktop or Docker Engine. From the
repository root, run each script after the previous one is ready.

```sh
./scripts/start-db.sh      # Wait for MySQL to be ready
./scripts/start-server.sh  # In a new terminal, wait for Server listening
./scripts/start-gui.sh     # In another terminal, open the desktop client
```

The database script starts MySQL in Docker and keeps its data in a named volume.
Use `docker stop cpws-mysql` to stop MySQL and **Ctrl+C** to stop the server.

### Optional Codex assistant

Install Mosquitto 2.x with its CLI clients, Python 3, and the Codex CLI. In your
Git checkout, sign in with `codex login`, then run the broker and bridge in
separate terminals.

```sh
./scripts/start-mqtt.sh
./scripts/start-bridge.sh
```

In **CPWS Assistant**, select **Connect** using the prefilled broker settings.
The client prompts for approval before running an action proposed by Codex.

## File transfers

Requires JDK 25, Maven, and MySQL 8.0+. Files are stored on disk. MySQL stores
access logs and optional per-file permissions. The existing endpoints remain:

- `PUT /fileUpload/<relative-path>` uploads or replaces a file.
- `GET /fileDownload/<relative-path>` returns the exact file bytes.

Nested paths, binary files, and empty files are supported. Missing files return
404, denied access returns 403, and oversized files return 413. The Java client
throws `IOException` for failed transfers and correctly escapes filenames.

### Command-line client

With the server running, use Java 25 to run the packaged client from another terminal.

```sh
java -jar target/cpws-1.0-SNAPSHOT.jar upload ./example.txt documents/example.txt
java -jar target/cpws-1.0-SNAPSHOT.jar download documents/example.txt ./downloaded.txt

# The same requests work without the Java client:
curl --fail --upload-file ./example.txt http://localhost:8080/fileUpload/documents/example.txt
curl --fail --output ./downloaded.txt http://localhost:8080/fileDownload/documents/example.txt
```

Downloads overwrite the supplied local file after a successful response; its
parent directory must already exist.

## Configuration

The table shows the shell script defaults. The Java launchers build the JAR
when needed. Set `CPWS_JAVA_HOME` if the scripts cannot find JDK 25. When
overriding `CPWS_PORT`, use the same value for the server and client. When
overriding `CPWS_MQTT_PORT`, use the same value for the broker, bridge, and GUI.

Docker publishes MySQL on `127.0.0.1:3306` by default. Stop any previous local
MySQL instance before reusing that port. [Docker port publishing](https://docs.docker.com/engine/network/port-publishing/)

For a separate instance, set
`CPWS_DB_CONTAINER` and `CPWS_DB_VOLUME` for the database script and use the
same `CPWS_DB_PORT` for the database, server, and GUI. MySQL initializes the
configured database and credentials when it first uses a new volume. For an
existing MySQL server, set `CPWS_DB_URL`, `CPWS_DB_USER`, and `CPWS_DB_PASSWORD`
for the server and GUI. The database user needs `CREATE`, `SELECT`, `INSERT`,
and `UPDATE` privileges for schema initialization and file transfers.

Other assistant bridges can implement the contract in `AssistantProtocol`.
The default topics are `cpws/assistant/request`, `cpws/assistant/response`, and
`cpws/assistant/tool-result`. Set `CPWS_MQTT_URI`, `CPWS_MQTT_USERNAME`, and
`CPWS_MQTT_PASSWORD` before starting the GUI to configure a different broker.
Remote brokers require `ssl://` or `wss://`.

| Environment variable | Default | Purpose |
| --- | --- | --- |
| `CPWS_DB_URL` | `jdbc:mysql://127.0.0.1:3306/cpws` | Database used by the server and GUI history |
| `CPWS_DB_USER` | `cpws` | Database username |
| `CPWS_DB_PASSWORD` | `local-cpws-password` | Local development password supplied by the scripts |
| `CPWS_STORAGE_DIR` | `storage` | Directory containing uploaded files |
| `CPWS_BIND_ADDRESS` | `127.0.0.1` | Server listen address |
| `CPWS_HOST` | `127.0.0.1` | Client's server address |
| `CPWS_PORT` | `8080` | Server and client port |
| `CPWS_MAX_FILE_BYTES` | `10485760` (10 MiB) | Upload and download limit |
| `CPWS_REQUIRE_AUTH` | `false` | Require per-file permissions |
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

## Team Members

- Anay Nagar
- Evan Overman
- Landon McCaslin
- Marshall Ramsey

## Design patterns

- **Strategy.** `CommunicatorServer` delegates file transfers and JavaScript
  execution through the injected `FileRequestHandler` and
  `LambdaRequestHandler` interfaces. The server uses
  `LocalFileRequestHandler` for filesystem storage and can substitute test
  handlers for either operation.
- **Data Access Object.** `FileAccessStore` defines permission and audit
  operations. `JdbcFileAccessStore` implements those operations in MySQL,
  while `LocalFileRequestHandler` manages file contents on disk and publishes
  complete uploads with an atomic rename.
- **Bearer-token authentication and per-file authorization.**
  `CommunicatorServer` hashes the bearer token and passes its hash in a
  `FileRequestContext`. When authorization is enabled, the storage handler
  requires an explicit grant for the exact path and operation.
- **Password verification for encrypted files.** `FileEncryption` verifies
  the file password before downloading or replacing an encrypted file. With
  bearer-token authorization enabled, the request must also have the matching
  permission grant.
