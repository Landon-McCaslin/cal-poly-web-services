package org.communication;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;

/** Client for the existing file upload and download endpoints. */
public class Communicator implements AutoCloseable {
    private final String peer;
    private final int port;
    private final String bearerToken;
    private final HttpClient client;

    public Communicator(String peer, int port) {
        this(peer, port, null);
    }

    public Communicator(String peer, int port, String bearerToken) {
        this.peer = peer;
        this.port = port;
        this.bearerToken = bearerToken;
        client = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(5))
            .build();
    }

    /** Upload a local file; successful uploads replace an existing remote file. */
    public void uploadFile(String localPath, String remotePath) throws IOException, InterruptedException {
        HttpRequest request = request("/fileUpload/", remotePath)
            .header("Content-Type", "application/octet-stream")
            .PUT(HttpRequest.BodyPublishers.ofFile(Path.of(localPath)))
            .build();
        requireSuccess(client.send(request, HttpResponse.BodyHandlers.ofByteArray()));
    }

    /** Read the file bytes. Missing files and other HTTP errors throw IOException. */
    public byte[] downloadFile(String remotePath) throws IOException, InterruptedException {
        HttpResponse<byte[]> response = client.send(request("/fileDownload/", remotePath).GET().build(),
            HttpResponse.BodyHandlers.ofByteArray());
        requireSuccess(response);
        return response.body();
    }

    private HttpRequest.Builder request(String prefix, String remotePath) throws IOException {
        if (remotePath == null || remotePath.isEmpty()) {
            throw new IOException("A remote file path is required");
        }
        try {
            // The component constructor escapes spaces, %, ?, # and Unicode safely.
            URI uri = new URI("http", null, peer, port, prefix + remotePath, null, null);
            HttpRequest.Builder request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(30));
            if (bearerToken != null && !bearerToken.isBlank()) {
                request.header("Authorization", "Bearer " + bearerToken);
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
