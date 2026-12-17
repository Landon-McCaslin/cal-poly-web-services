package org.communication;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;

/**
 * Client for HTTP communication with server.
 *
 * Updated by Landon McCaslin to support the revised HTTP file transfer API and optional file passwords.
 *
 * @author Evan Overman
 * @version 2.1.0
 */
public class Communicator implements AutoCloseable {
    private final String peer;
    private final int port;
    private final String bearerToken;
    private final String scheme;
    private final HttpClient client;

    public Communicator(String peer, int port) {
        this(peer, port, null);
    }

    public Communicator(String peer, int port, String bearerToken) {
        this(peer, port, bearerToken, false);
    }

    public Communicator(String peer, int port, String bearerToken, boolean https) {
        this.peer = peer;
        this.port = port;
        this.bearerToken = bearerToken;
        this.scheme = https ? "https" : "http";
        client = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(5))
            .build();
    }

    /** Upload a local file; successful uploads replace an existing remote file. */
    public void uploadFile(String localPath, String remotePath) throws IOException, InterruptedException {
        uploadFile(localPath, remotePath, null);
    }

    /** Supply a file password to encrypt the upload on the server. */
    public void uploadFile(String localPath, String remotePath, String password) throws IOException, InterruptedException {
        HttpRequest request = request("/fileUpload/", remotePath, password)
            .header("Content-Type", "application/octet-stream")
            .PUT(HttpRequest.BodyPublishers.ofFile(Path.of(localPath)))
            .build();
        requireSuccess(client.send(request, HttpResponse.BodyHandlers.ofByteArray()));
    }

    /** Read the file bytes. Missing files and other HTTP errors throw IOException. */
    public byte[] downloadFile(String remotePath) throws IOException, InterruptedException {
        return downloadFile(remotePath, null);
    }

    /** Supply the file password to download an encrypted file. */
    public byte[] downloadFile(String remotePath, String password) throws IOException, InterruptedException {
        HttpResponse<byte[]> response = client.send(request("/fileDownload/", remotePath, password).GET().build(),
            HttpResponse.BodyHandlers.ofByteArray());
        requireSuccess(response);
        return response.body();
    }

    /** Submit JavaScript source and return its console output or failure result. */
    public LambdaResult runLambda(String source) throws IOException, InterruptedException {
        if (source == null) {
            return new LambdaResult(SnippetValidator.INVALID_SNIPPET, "JavaScript source must not be empty.");
        }
        HttpRequest request = request("/", "runLambda", null)
            .header("Content-Type", "text/plain; charset=utf-8")
            .PUT(HttpRequest.BodyPublishers.ofString(source, StandardCharsets.UTF_8))
            .build();
        HttpResponse<byte[]> response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
        try {
            return LambdaResult.deserialize(new String(response.body(), StandardCharsets.UTF_8));
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid lambda response (HTTP " + response.statusCode() + ")", e);
        }
    }

    private HttpRequest.Builder request(String prefix, String remotePath, String password) throws IOException {
        if (remotePath == null || remotePath.isEmpty()) {
            throw new IOException("A remote file path is required");
        }
        try {
            // The component constructor escapes spaces, %, ?, # and Unicode safely.
            URI uri = new URI(scheme, null, peer, port, prefix + remotePath, null, null);
            HttpRequest.Builder request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(30));
            if (bearerToken != null && !bearerToken.isBlank()) {
                request.header("Authorization", "Bearer " + bearerToken);
            }
            if (password != null) {
                request.header(FilePasswordHeader.NAME, FilePasswordHeader.encode(password));
            }
            return request;
        } catch (URISyntaxException e) {
            throw new IOException("Invalid server address or file path", e);
        }
    }

    private static void requireSuccess(HttpResponse<byte[]> response) throws IOException {
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IOException("File transfer failed (HTTP " + response.statusCode() + ")");
        }
    }

    @Override
    public void close() {
        client.close();
    }
}
