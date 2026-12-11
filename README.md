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

## JavaScript execution

`Communicator.runLambda(source)` returns a `LambdaResult` containing console
output (stdout and stderr) and an execution code:

| Code | Meaning |
| --- | --- |
| 0 | Success |
| 1 | JavaScript syntax/runtime error or denied access |
| 2 | Resource limit exceeded; the message identifies the limit |
| 3 | Sandbox failure; details are logged on the server |
| 4 | Invalid snippet: unsupported file type, blank source, or source too large |

Output produced before a script fails is preserved. Scripts have a one-second
CPU time limit and bounded memory and output. Each request gets its own sandbox.
Fatal JVM/native crashes are outside this in-process sandbox's protection.

Use Java 25 and run `mvn test`. When launching the application on the class path,
include `--enable-native-access=ALL-UNNAMED` in the Java VM options.

### Submitting a file

Use `client.runLambdaFile(Path.of("hello.js"))` to upload and immediately run a
local file, or `client.runLambda("hello.js", source)` for a named snippet.
Only lowercase `.js` extensions are accepted. Source must be nonblank and at
most 64 KiB (65,536 UTF-8 bytes). Files are executed immediately, not stored.

`runLambda(source)` remains available for inline JavaScript. For HTTP callers,
`PUT /runLambda` accepts UTF-8 source and an optional `X-Script-Filename` header;
omitting it treats the source as an inline JavaScript snippet.
Invalid filenames and blank source return HTTP 400; oversized bodies return
HTTP 413. Both carry a `LambdaResult` with code 4 and a readable error message.
The server reads at most 65,537 source bytes before deciding whether to reject
the upload, including when the request has no `Content-Length` header.
