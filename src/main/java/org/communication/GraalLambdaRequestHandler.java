package org.example;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.PolyglotException;
import org.graalvm.polyglot.SandboxPolicy;

/**
 * Executes JavaScript with GraalVM's untrusted-code sandbox.
 *
 * <p>Each call owns a fresh context and engine, so scripts do not share state.
 * File, network, process, and Java host access are prohibited by the sandbox.
 * Console output (including stderr) is returned; the script's final expression
 * is not a return value. Result codes describe execution, not OS exit codes.
 *
 * <p>Requires the GraalVM JavaScript isolate runtime. When running on the class
 * path, launch Java with {@code --enable-native-access=ALL-UNNAMED}.
 * Isolation is within this process; fatal native crashes are not contained.
 */
public final class GraalLambdaRequestHandler implements LambdaRequestHandler {
    public static final int SUCCESS = 0;
    public static final int SCRIPT_ERROR = 1;
    public static final int RESOURCE_LIMIT = 2;

    private static final String CPU_TIME_LIMIT = "1s";
    private static final String ISOLATE_MEMORY_LIMIT = "256MB";
    private static final String GUEST_MEMORY_LIMIT = "64MB";
    private static final String OUTPUT_LIMIT = "64KB";
    private static final int MAX_ERROR_CHARACTERS = 4096;

    @Override
    public LambdaResult handleLambda(String scriptText) {
        if (scriptText == null) {
            return new LambdaResult(SCRIPT_ERROR, "No JavaScript source provided.");
        }

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (Context context = Context.newBuilder("js")
                .sandbox(SandboxPolicy.UNTRUSTED)
                .in(InputStream.nullInputStream())
                .out(output)
                .err(output)
                .option("engine.MaxIsolateMemory", ISOLATE_MEMORY_LIMIT)
                .option("sandbox.MaxHeapMemory", GUEST_MEMORY_LIMIT)
                .option("sandbox.MaxCPUTime", CPU_TIME_LIMIT)
                .option("sandbox.MaxASTDepth", "64")
                .option("sandbox.MaxStackFrames", "256")
                .option("sandbox.MaxThreads", "1")
                .option("sandbox.MaxOutputStreamSize", OUTPUT_LIMIT)
                .option("sandbox.MaxErrorStreamSize", OUTPUT_LIMIT)
                .build()) {
            context.eval("js", scriptText);
            return new LambdaResult(SUCCESS, output.toString(StandardCharsets.UTF_8));
        } catch (PolyglotException exception) {
            int code = exception.isResourceExhausted() ? RESOURCE_LIMIT : SCRIPT_ERROR;
            String message = exception.isResourceExhausted()
                    ? "Execution limit exceeded."
                    : exception.getMessage();
            // Guest exception messages can be arbitrarily large, just like output.
            if (message.length() > MAX_ERROR_CHARACTERS) {
                message = message.substring(0, MAX_ERROR_CHARACTERS);
            }
            String captured = output.toString(StandardCharsets.UTF_8);
            return new LambdaResult(code,
                    captured + (captured.isEmpty() || captured.endsWith("\n") ? "" : "\n") + message);
        }
    }
}
