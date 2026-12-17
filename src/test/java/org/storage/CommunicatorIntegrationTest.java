package org.storage;

import org.communication.Communicator;
import org.communication.CommunicatorServer;
import org.communication.FileRequestHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests file transfers, including password-protected files, against a real HTTP server without MySQL.
 *
 * @author Landon McCaslin
 * @version 1.1.0
 */
@Timeout(10)
class CommunicatorIntegrationTest {
    @TempDir
    Path temporaryDirectory;

    private RecordingHandler handler;
    private CommunicatorServer server;
    private HttpClient http;

    @BeforeEach
    void startServer() throws IOException {
        handler = new RecordingHandler();
        server = new CommunicatorServer("127.0.0.1", 0, handler, 16);
        http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(2)).build();
    }

    @AfterEach
    void stopServer() {
        server.close();
        http.close();
    }

    @Test
    void clientRoundTripsBinaryAndEmptyFilesWithEncodedNames() throws Exception {
        try (Communicator client = new Communicator("127.0.0.1", server.getPort())) {
            byte[][] contents = {new byte[]{0, 1, -1, 10, 13, -128}, new byte[0]};
            String[] names = {"nested/a b-雪%?#.bin", "empty.txt"};

            for (int i = 0; i < contents.length; i++) {
                Path local = temporaryDirectory.resolve("upload-" + i);
                Files.write(local, contents[i]);
                client.uploadFile(local.toString(), names[i]);
                assertArrayEquals(contents[i], handler.files.get(names[i]));
                assertArrayEquals(contents[i], client.downloadFile(names[i]));
            }
        }
    }

    @Test
    void clientPropagatesUploadAndDownloadFailures() throws Exception {
        try (Communicator client = new Communicator("127.0.0.1", server.getPort())) {
            IOException missing = assertThrows(IOException.class, () -> client.downloadFile("missing"));
            assertTrue(missing.getMessage().contains("404"));

            handler.failure = new FileTransferException(403, "Access denied");
            Path local = Files.write(temporaryDirectory.resolve("upload"), new byte[]{1});
            IOException denied = assertThrows(IOException.class,
                    () -> client.uploadFile(local.toString(), "forbidden"));
            assertTrue(denied.getMessage().contains("403"));
            assertFalse(handler.files.containsKey("forbidden"));
        }
    }

    @Test
    void acceptsOnlyTheEndpointMethod() throws Exception {
        HttpResponse<byte[]> wrongUpload = send("/fileUpload/name", "GET",
                HttpRequest.BodyPublishers.noBody());
        assertEquals(405, wrongUpload.statusCode());
        assertEquals("PUT", wrongUpload.headers().firstValue("Allow").orElseThrow());

        HttpResponse<byte[]> wrongDownload = send("/fileDownload/name", "PUT",
                HttpRequest.BodyPublishers.ofByteArray(new byte[]{1}));
        assertEquals(405, wrongDownload.statusCode());
        assertEquals("GET", wrongDownload.headers().firstValue("Allow").orElseThrow());
        assertEquals(0, handler.requests.get());
    }

    @Test
    void rejectsPrefixCollisionsAndEmptyFileNames() throws Exception {
        assertEquals(404, send("/fileDownloadExtra/name", "GET",
                HttpRequest.BodyPublishers.noBody()).statusCode());
        assertEquals(404, send("/fileUploadExtra/name", "PUT",
                HttpRequest.BodyPublishers.noBody()).statusCode());
        assertEquals(400, send("/fileDownload/", "GET",
                HttpRequest.BodyPublishers.noBody()).statusCode());
        assertEquals(400, send("/fileUpload/", "PUT",
                HttpRequest.BodyPublishers.noBody()).statusCode());
        assertEquals(0, handler.requests.get());
    }

    @Test
    void stripsQueryAndDecodesTheFileNameExactlyOnce() throws Exception {
        byte[] expected = {4, 5};
        handler.files.put("name%2E%2E%2F.txt", expected);

        HttpResponse<byte[]> response = send("/fileDownload/name%252E%252E%252F.txt?ignored=yes",
                "GET", HttpRequest.BodyPublishers.noBody());

        assertEquals(200, response.statusCode());
        assertArrayEquals(expected, response.body());
        assertEquals("name%2E%2E%2F.txt", handler.lastPath);
    }

    @Test
    void rejectsFixedLengthAndChunkedUploadsAboveLimit() throws Exception {
        byte[] oversized = new byte[17];
        assertEquals(413, send("/fileUpload/large", "PUT",
                HttpRequest.BodyPublishers.ofByteArray(oversized)).statusCode());
        assertEquals(413, send("/fileUpload/chunked", "PUT",
                HttpRequest.BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(oversized)))
                .statusCode());
        assertEquals(0, handler.requests.get());

        byte[] limit = new byte[16];
        assertEquals(200, send("/fileUpload/exact", "PUT",
                HttpRequest.BodyPublishers.ofByteArray(limit)).statusCode());
        assertArrayEquals(limit, handler.files.get("exact"));
    }

    @Test
    void hashesBearerTokenBeforePassingItToTheHandler() throws Exception {
        String token = "test-access-token-123";
        try (Communicator client = new Communicator("127.0.0.1", server.getPort(), token)) {
            handler.files.put("private", new byte[]{9});

            assertArrayEquals(new byte[]{9}, client.downloadFile("private"));

            String expectedHash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
            assertEquals(expectedHash, handler.lastContext.tokenHash());
            assertNotEquals(token, handler.lastContext.tokenHash());
            assertTrue(handler.lastContext.remoteAddress().contains("127.0.0.1"));
        }
    }

    @Test
    void anonymousRequestStillIncludesRemoteAddress() throws Exception {
        handler.files.put("public", new byte[0]);
        assertEquals(200, send("/fileDownload/public", "GET",
                HttpRequest.BodyPublishers.noBody()).statusCode());
        assertNull(handler.lastContext.tokenHash());
        assertTrue(handler.lastContext.remoteAddress().contains("127.0.0.1"));
    }

    @Test
    void rejectsMalformedAuthorizationBeforeCallingTheHandler() throws Exception {
        for (String authorization : new String[]{"Basic abc", "Bearer", "Bearer two tokens"}) {
            HttpRequest request = HttpRequest.newBuilder(uri("/fileDownload/private"))
                    .timeout(Duration.ofSeconds(3))
                    .header("Authorization", authorization).GET().build();
            assertEquals(400, http.send(request, HttpResponse.BodyHandlers.ofByteArray()).statusCode());
        }
        assertEquals(0, handler.requests.get());
    }

    @Test
    void rejectsInvalidFilePasswordHeadersBeforeCallingTheHandler() throws Exception {
        for (String password : new String[]{"=", "_w", "a".repeat(1367)}) {
            HttpRequest request = HttpRequest.newBuilder(uri("/fileDownload/private"))
                    .header("X-CPWS-File-Password", password).GET().build();
            assertEquals(400, http.send(request, HttpResponse.BodyHandlers.ofByteArray()).statusCode());
        }
        HttpRequest duplicate = HttpRequest.newBuilder(uri("/fileDownload/private"))
                .header("X-CPWS-File-Password", "YQ").header("X-CPWS-File-Password", "Yg").GET().build();
        assertEquals(400, http.send(duplicate, HttpResponse.BodyHandlers.ofByteArray()).statusCode());
        assertEquals(0, handler.requests.get());
    }

    @Test
    void clientOptsIntoEncryptionAndCanRetrieveAnEncryptedEmptyFile() throws Exception {
        FileAccessStore store = new FileAccessStore() {
            @Override
            public boolean isAllowed(String path, String operation, FileRequestContext context) {
                return false;
            }

            @Override
            public long beginAccess(String path, String operation, FileRequestContext context) {
                return 1;
            }

            @Override
            public void finishAccess(long requestId, int statusCode, long byteCount) {}
        };
        Path root = temporaryDirectory.resolve("storage");
        LocalFileRequestHandler storage = new LocalFileRequestHandler(root, store, false, 16);
        try (var encryptedServer = new CommunicatorServer("127.0.0.1", 0, storage, 16);
             var client = new Communicator("127.0.0.1", encryptedServer.getPort())) {
            Path local = Files.createFile(temporaryDirectory.resolve("empty"));
            String password = "Päss 雪 🔑";
            client.uploadFile(local.toString(), "notes/empty file", password);
            assertTrue(Files.size(root.resolve("notes/empty file")) > 0);
            IOException denied = assertThrows(IOException.class, () -> client.downloadFile("notes/empty file"));
            assertTrue(denied.getMessage().contains("403"));
            assertArrayEquals(new byte[0], client.downloadFile("notes/empty file", password));
        }
    }

    @Test
    void mapsHandlerFailuresWithoutExposingInternalDetails() throws Exception {
        handler.failure = new FileTransferException(503, "Access database unavailable");
        assertEquals(503, send("/fileDownload/file", "GET",
                HttpRequest.BodyPublishers.noBody()).statusCode());

        handler.failure = new IOException("private database password and filesystem details");
        HttpResponse<byte[]> response = send("/fileDownload/file", "GET",
                HttpRequest.BodyPublishers.noBody());
        assertEquals(500, response.statusCode());
        assertFalse(new String(response.body(), StandardCharsets.UTF_8).contains("private"));
    }

    private HttpResponse<byte[]> send(String path, String method, HttpRequest.BodyPublisher body)
            throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(3))
                .method(method, body).build();
        return http.send(request, HttpResponse.BodyHandlers.ofByteArray());
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + server.getPort() + path);
    }

    /**
     * Records HTTP requests routed to the file handler for assertions.
     *
     * @author Landon McCaslin
     * @version 1.0.0
     */
    private static final class RecordingHandler implements FileRequestHandler {
        final Map<String, byte[]> files = new ConcurrentHashMap<>();
        final AtomicInteger requests = new AtomicInteger();
        volatile String lastPath;
        volatile FileRequestContext lastContext;
        volatile IOException failure;

        @Override
        public byte[] handleDownloadRequest(String path) throws IOException {
            return handleDownloadRequest(path, FileRequestContext.ANONYMOUS);
        }

        @Override
        public void handleUploadRequest(String path, byte[] contents) throws IOException {
            handleUploadRequest(path, contents, FileRequestContext.ANONYMOUS);
        }

        @Override
        public byte[] handleDownloadRequest(String path, FileRequestContext context) throws IOException {
            record(path, context);
            byte[] result = files.get(path);
            if (result == null) {
                throw new FileTransferException(404, "File not found");
            }
            return result;
        }

        @Override
        public void handleUploadRequest(String path, byte[] contents, FileRequestContext context)
                throws IOException {
            record(path, context);
            files.put(path, contents.clone());
        }

        private void record(String path, FileRequestContext context) throws IOException {
            requests.incrementAndGet();
            lastPath = path;
            lastContext = context;
            if (failure != null) {
                throw failure;
            }
        }
    }
}
