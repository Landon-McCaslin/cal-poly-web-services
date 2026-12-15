package org.communication;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** Runs the actual command-line client in a child JVM against the HTTP server. */
@Timeout(30)
class MainIntegrationTest {
    private static CommunicatorServer server;
    @TempDir
    Path directory;

    @BeforeAll
    static void startServer() throws Exception {
        server = new CommunicatorServer("127.0.0.1", 0, new TestFileRequestHandler(), 16);
    }

    @AfterAll
    static void stopServer() {
        if (server != null) {
            server.close();
        }
    }

    @Test
    void submitsALocalScriptAndDisplaysItsOutput() throws Exception {
        Result result = runScript("console.log('hello from the CLI');");

        assertEquals(0, result.code(), result.output());
        assertTrue(result.output().contains("hello from the CLI"), result.output());
    }

    @Test
    void reportsSuccessForAScriptWithoutOutput() throws Exception {
        Result result = runScript("1 + 2;");

        assertEquals(0, result.code(), result.output());
        assertTrue(result.output().contains("Execution succeeded."), result.output());
    }

    @Test
    void displaysScriptErrorsAndUsesAFailureExitCode() throws Exception {
        Result result = runScript("print('before'); throw new Error('broken');");

        assertEquals(1, result.code(), result.output());
        assertTrue(result.output().contains("before"), result.output());
        assertTrue(result.output().contains("broken"), result.output());
    }

    @Test
    void displaysTimeoutsAndCanRunAnotherScript() throws Exception {
        Result result = runScript("while (true) {}");

        assertEquals(1, result.code(), result.output());
        assertTrue(result.output().contains("CPU time limit"), result.output());
        assertEquals(0, runScript("print('recovered');").code());
    }

    @Test
    void reportsBlankAndOversizedSubmissions() throws Exception {
        Result empty = runScript(" \n\t");
        assertEquals(1, empty.code(), empty.output());
        assertTrue(empty.output().contains("must not be empty"), empty.output());

        Result large = runScript("x".repeat(SnippetValidator.MAX_SOURCE_BYTES + 1));
        assertEquals(1, large.code(), large.output());
        assertTrue(large.output().contains(SnippetValidator.SIZE_ERROR), large.output());
    }

    @Test
    void reportsMissingLocalFilesWithoutAStackTrace() throws Exception {
        Result result = run(directory.resolve("missing-script"));

        assertEquals(1, result.code(), result.output());
        assertTrue(result.output().contains("Unable to run JavaScript:"), result.output());
        assertFalse(result.output().contains("at org.communication"), result.output());
    }

    private Result runScript(String source) throws Exception {
        Path script = Files.createTempFile(directory, "snippet-", ".txt");
        Files.writeString(script, source, StandardCharsets.UTF_8);
        return run(script);
    }

    private Result run(Path script) throws Exception {
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String classpath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
        ProcessBuilder builder = new ProcessBuilder(java, "--enable-native-access=ALL-UNNAMED", "-cp", classpath,
                "org.communication.Main", "run", script.toString()).redirectErrorStream(true);
        builder.environment().put("CPWS_HOST", "127.0.0.1");
        builder.environment().put("CPWS_PORT", Integer.toString(server.getPort()));
        builder.environment().put("CPWS_HTTPS", "false");
        Path output = Files.createTempFile(directory, "cli-", ".log");
        builder.redirectOutput(output.toFile());
        Process process = builder.start();
        try {
            assertTrue(process.waitFor(15, TimeUnit.SECONDS), "CLI did not finish within 15 seconds");
            return new Result(process.exitValue(), Files.readString(output, StandardCharsets.UTF_8));
        } finally {
            if (process.isAlive()) {
                process.destroyForcibly().waitFor();
            }
        }
    }

    private record Result(int code, String output) {
    }
}
