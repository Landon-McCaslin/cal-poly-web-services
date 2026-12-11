package org.example;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpClient.Redirect;
import java.net.http.HttpClient.Version;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

/**
 * Client end of client-server communication.
 *
 * @author Evan Overman
 * @version 2.0.0
 */
public class Communicator {
    private InetSocketAddress peerAddress;
    private HttpClient client;

    /*
     * Construct a new `Communicator` for talking to the given peer (should be
     * an address or hostname) on the given port.
     */
    public Communicator(String peer, int port) {
        peerAddress = new InetSocketAddress(peer, port);

        // Client options from:
        // https://docs.oracle.com/en/java/javase/11/docs/api/java.net.http/java/net/http/HttpClient.html
        client = HttpClient.newBuilder()
            .version(Version.HTTP_1_1)
            .followRedirects(Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(5))
            .proxy(ProxySelector.of(peerAddress))
            .build();
    }

    /**
     * Upload a local file to the server to be placed at the given `remotePath`.
     */
    public void uploadFile(String localPath, String remotePath) throws IOException, InterruptedException {
        byte[] contents = Files.readAllBytes(Path.of(localPath));
        put("/fileUpload/" + remotePath, contents);
    }

    /**
     * Download a file, and empty byte array should be interpreted as a missing
     * file.
     */
    public byte[] downloadFile(String remotePath) throws IOException, InterruptedException {
        return get("/fileDownload/" + remotePath).body();
    }

    /**
     * Run a lambda with the given script text.
     */
    public LambdaResult runLambda(String scriptText) throws IOException, InterruptedException {
        HttpResponse<byte[]> res = put("/runLambda", scriptText.getBytes());
        String text = new String(res.body());
        LambdaResult lambdaRes = LambdaResult.deserialize(text);
        return lambdaRes;
    }

    /**
     * Get textual (UTF-8) data from the given path of the server.
     */
    private HttpResponse<byte[]> get(String path) throws IOException, InterruptedException {
        String totalPath = "http://" + peerAddress.getHostName() + ":" + peerAddress.getPort() + path;
        
        HttpRequest req = HttpRequest.newBuilder()
            .version(Version.HTTP_1_1)
            .GET()
            .uri(URI.create(totalPath))
            .build();

        return client.send(req, BodyHandlers.ofByteArray());
    }

    /**
     * Put textual data to the given path. You can probably ignore the return
     * value of this method.
     */
    private HttpResponse<byte[]> put(String path, byte[] content) throws IOException, InterruptedException {
        String totalPath = "http://" + peerAddress.getHostName() + ":" + peerAddress.getPort() + path;

        HttpRequest req = HttpRequest.newBuilder()
            .version(Version.HTTP_1_1)
            .PUT(BodyPublishers.ofByteArray(content))
            .uri(URI.create(totalPath))
            .build();

        return client.send(req, BodyHandlers.ofByteArray());
    }
}
