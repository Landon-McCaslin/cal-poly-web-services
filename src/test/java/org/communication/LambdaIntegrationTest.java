package org.communication;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@Timeout(15)
/**
 * LambdaIntegrationTest
 * 
 * @author Anay Nagar
 * @version 1.0.0
 */
class LambdaIntegrationTest {
    private CommunicatorServer server;
    private Communicator client;
    private final AtomicInteger executions = new AtomicInteger();

    @BeforeEach
    void startServer() throws Exception {
        GraalLambdaRequestHandler handler = new GraalLambdaRequestHandler();
        server = new CommunicatorServer("127.0.0.1", 0, new TestFileRequestHandler(), 16, source -> {
            executions.incrementAndGet();
            return handler.handleLambda(source);
        });
        client = new Communicator("127.0.0.1", server.getPort());
    }

    @AfterEach
    void stopServer() {
        client.close();
        server.close();
    }

    @Test
    void runsJavaScriptAndReturnsUtf8Output() throws Exception {
        LambdaResult result = client.runLambda("print('caf\u00e9'); console.error('warning');");

        assertEquals(GraalLambdaRequestHandler.SUCCESS, result.getReturnCode(), result.getOutput());
        assertEquals("caf\u00e9\nwarning\n", result.getOutput());
        assertEquals(1, executions.get());
    }

    @Test
    void returnsSuccessfulResultsWithoutOutput() throws Exception {
        LambdaResult result = client.runLambda("1 + 2;");

        assertEquals(GraalLambdaRequestHandler.SUCCESS, result.getReturnCode(), result.getOutput());
        assertEquals("", result.getOutput());
    }

    @Test
    void rejectsBlankSourceBeforeExecution() throws Exception {
        for (String source : new String[] {"", " \n\t"}) {
            LambdaResult result = client.runLambda(source);
            assertEquals(SnippetValidator.INVALID_SNIPPET, result.getReturnCode());
            assertEquals("JavaScript source must not be empty.", result.getOutput());
        }
        assertEquals(0, executions.get());
    }

    @Test
    void acceptsExactlyTheSourceByteLimitIndependentlyOfTheFileLimit() throws Exception {
        String source = "print('boundary');";
        source += " ".repeat(SnippetValidator.MAX_SOURCE_BYTES - source.length());

        LambdaResult result = client.runLambda(source);

        assertEquals(GraalLambdaRequestHandler.SUCCESS, result.getReturnCode(), result.getOutput());
        assertEquals("boundary\n", result.getOutput());
    }

    @Test
    void rejectsOversizedSourceByUtf8ByteCountBeforeExecution() throws Exception {
        String[] sources = {
                "print('must not run');" + " ".repeat(SnippetValidator.MAX_SOURCE_BYTES),
                "// " + "\u00e9".repeat(SnippetValidator.MAX_SOURCE_BYTES / 2)
        };
        for (String source : sources) {
            LambdaResult result = client.runLambda(source);
            assertEquals(SnippetValidator.INVALID_SNIPPET, result.getReturnCode());
            assertEquals(SnippetValidator.SIZE_ERROR, result.getOutput());
        }
        assertEquals(0, executions.get());
    }

    @Test
    void boundsBodiesWithAndWithoutContentLength() throws Exception {
        byte[] source = "x".repeat(SnippetValidator.MAX_SOURCE_BYTES + 1).getBytes(StandardCharsets.UTF_8);
        HttpRequest.BodyPublisher[] bodies = {
                HttpRequest.BodyPublishers.ofByteArray(source),
                HttpRequest.BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(source))
        };
        try (HttpClient http = HttpClient.newHttpClient()) {
            for (HttpRequest.BodyPublisher body : bodies) {
                HttpResponse<String> response = send(http, "/runLambda", "PUT", body);
                assertEquals(413, response.statusCode());
                LambdaResult result = LambdaResult.deserialize(response.body());
                assertEquals(SnippetValidator.INVALID_SNIPPET, result.getReturnCode());
                assertEquals(SnippetValidator.SIZE_ERROR, result.getOutput());
            }
        }
        assertEquals(0, executions.get());
        assertEquals(GraalLambdaRequestHandler.SUCCESS, client.runLambda("print('recovered');").getReturnCode());
    }

    @Test
    void rejectsOtherMethodsAndPrefixCollisions() throws Exception {
        try (HttpClient http = HttpClient.newHttpClient()) {
            HttpResponse<String> wrongMethod = send(http, "/runLambda", "POST",
                    HttpRequest.BodyPublishers.ofString("print('must not run');"));
            assertEquals(405, wrongMethod.statusCode());
            assertEquals("PUT", wrongMethod.headers().firstValue("Allow").orElseThrow());
            assertEquals(404, send(http, "/runLambda-extra", "PUT",
                    HttpRequest.BodyPublishers.ofString("print('must not run');")).statusCode());
        }
        assertEquals(0, executions.get());
    }

    @Test
    void reportsScriptErrorsDeniedAccessAndTimeoutThenRecovers() throws Exception {
        LambdaResult error = client.runLambda("print('before'); throw new Error('broken');");
        assertEquals(GraalLambdaRequestHandler.SCRIPT_ERROR, error.getReturnCode());
        assertTrue(error.getOutput().startsWith("before\n"), error.getOutput());
        assertTrue(error.getOutput().contains("broken"), error.getOutput());

        LambdaResult denied = client.runLambda("Java.type('java.nio.file.Files');");
        assertEquals(GraalLambdaRequestHandler.SCRIPT_ERROR, denied.getReturnCode());
        assertFalse(denied.getOutput().isBlank());

        LambdaResult timeout = client.runLambda("while (true) {}");
        assertEquals(GraalLambdaRequestHandler.RESOURCE_LIMIT, timeout.getReturnCode());
        assertTrue(timeout.getOutput().contains("CPU time limit"), timeout.getOutput());
        assertEquals(GraalLambdaRequestHandler.SUCCESS, client.runLambda("print('still running');").getReturnCode());
    }

    private HttpResponse<String> send(HttpClient http, String path, String method,
                                      HttpRequest.BodyPublisher body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.getPort() + path))
                .timeout(Duration.ofSeconds(10)).method(method, body).build();
        return http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }
}
