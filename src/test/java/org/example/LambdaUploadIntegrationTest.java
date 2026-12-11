package org.example;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

@Timeout(30)
class LambdaUploadIntegrationTest {
    private static CommunicatorServer server;
    private static Communicator client;

    @BeforeAll
    static void startServer() throws Exception {
        server = new CommunicatorServer(0, new TestFileRequestHandler(), new GraalLambdaRequestHandler());
        client = new Communicator("localhost", server.getPort());
    }

    @AfterAll
    static void stopServer() {
        if (server != null) {
            server.close();
        }
    }

    @Test
    void preservesInlineScriptRequests() throws Exception {
        LambdaResult result = client.runLambda("print('hello');");

        assertEquals(GraalLambdaRequestHandler.SUCCESS, result.getReturnCode(), result.getOutput());
        assertEquals("hello\n", result.getOutput());
    }

    @Test
    void uploadsAndRunsAJavaScriptFile(@TempDir Path directory) throws Exception {
        Path file = Files.writeString(directory.resolve("hello.js"), "console.log('hello from a file');");

        LambdaResult result = client.runLambdaFile(file);

        assertEquals(GraalLambdaRequestHandler.SUCCESS, result.getReturnCode(), result.getOutput());
        assertEquals("hello from a file\n", result.getOutput());
    }

    @Test
    void rejectsUnsupportedFilesBeforeExecution(@TempDir Path directory) throws Exception {
        Path file = Files.writeString(directory.resolve("hello.py"), "print('must not run');");

        LambdaResult result = client.runLambdaFile(file);

        assertEquals(SnippetValidator.INVALID_SNIPPET, result.getReturnCode());
        assertEquals("Only .js JavaScript files are supported.", result.getOutput());
    }

    @Test
    void rejectsBlankUploads() throws Exception {
        LambdaResult result = client.runLambda("empty.js", " \n\t");

        assertEquals(SnippetValidator.INVALID_SNIPPET, result.getReturnCode());
        assertEquals("JavaScript source must not be empty.", result.getOutput());
    }

    @Test
    void acceptsAnUploadExactlyAtTheByteLimit() throws Exception {
        String source = "print('boundary');";
        source += " ".repeat(SnippetValidator.MAX_SOURCE_BYTES - source.length());

        LambdaResult result = client.runLambda("boundary.js", source);

        assertEquals(GraalLambdaRequestHandler.SUCCESS, result.getReturnCode(), result.getOutput());
        assertEquals("boundary\n", result.getOutput());
    }

    @Test
    void rejectsOversizedLocalFiles(@TempDir Path directory) throws Exception {
        Path file = Files.writeString(directory.resolve("large.js"),
                "x".repeat(SnippetValidator.MAX_SOURCE_BYTES + 1));

        LambdaResult result = client.runLambdaFile(file);

        assertEquals(SnippetValidator.INVALID_SNIPPET, result.getReturnCode());
        assertEquals(SnippetValidator.SIZE_ERROR, result.getOutput());
    }

    @Test
    void rejectsOversizedHttpBodiesWithAndWithoutContentLength() throws Exception {
        byte[] source = "x".repeat(SnippetValidator.MAX_SOURCE_BYTES + 1).getBytes(StandardCharsets.UTF_8);
        HttpRequest.BodyPublisher[] bodies = {
                HttpRequest.BodyPublishers.ofByteArray(source),
                HttpRequest.BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(source))
        };
        try (HttpClient http = HttpClient.newHttpClient()) {
            for (HttpRequest.BodyPublisher body : bodies) {
                HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + server.getPort() + "/runLambda"))
                        .timeout(Duration.ofSeconds(10))
                        .header("X-Script-Filename", "large.js")
                        .PUT(body).build();

                HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                LambdaResult result = LambdaResult.deserialize(response.body());

                assertEquals(413, response.statusCode());
                assertEquals(SnippetValidator.INVALID_SNIPPET, result.getReturnCode());
                assertEquals(SnippetValidator.SIZE_ERROR, result.getOutput());
            }
        }
        assertEquals(GraalLambdaRequestHandler.SUCCESS, client.runLambda("print('recovered');").getReturnCode());
    }

    @Test
    void returnsScriptFailuresAndTimeoutsThroughTheClient() throws Exception {
        LambdaResult error = client.runLambda("error.js", "print('before'); throw new Error('broken');");
        assertEquals(GraalLambdaRequestHandler.SCRIPT_ERROR, error.getReturnCode());
        assertTrue(error.getOutput().startsWith("before\n"), error.getOutput());
        assertTrue(error.getOutput().contains("broken"), error.getOutput());

        LambdaResult timeout = client.runLambda("loop.js", "while (true) {}");
        assertEquals(GraalLambdaRequestHandler.RESOURCE_LIMIT, timeout.getReturnCode());
        assertTrue(timeout.getOutput().contains("CPU time limit"), timeout.getOutput());
        assertEquals(GraalLambdaRequestHandler.SUCCESS, client.runLambda("print('still running');").getReturnCode());
    }
}
