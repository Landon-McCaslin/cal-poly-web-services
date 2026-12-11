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

Output produced before a script fails is preserved. Scripts have a one-second
CPU time limit and bounded memory and output. Each request gets its own sandbox.
Fatal JVM/native crashes are outside this in-process sandbox's protection.

Use Java 25 and run `mvn test`. When launching the application on the class path,
include `--enable-native-access=ALL-UNNAMED` in the Java VM options.
