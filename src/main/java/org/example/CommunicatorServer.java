package org.example;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.sun.net.httpserver.HttpServer;

/**
 * Server end of server-client communication.
 *
 * @author Evan Overman
 * @version 2.0.0
 */
public class CommunicatorServer implements AutoCloseable {
    private static final int BACKLOCK = 256;

    private HttpServer server;
    private final ExecutorService executor;

    public CommunicatorServer(
        int port,
        FileRequestHandler fileHandler,
        LambdaRequestHandler lambdaHandler
    ) throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", port), BACKLOCK);

        server.createContext("/fileDownload", (exchange) -> {
            byte[] res = fileHandler.handleDownloadRequest(exchange.getRequestURI().toString());
            exchange.sendResponseHeaders(200, res.length);
            exchange.getResponseBody().write(res);
            exchange.getResponseBody().flush();
            exchange.getResponseBody().close();
        });

        server.createContext("/fileUpload", (exchange) -> {
            fileHandler.handleUploadRequest(
                exchange.getRequestURI().toString(),
                exchange.getRequestBody().readAllBytes()
            );

            exchange.sendResponseHeaders(200, 0);
            exchange.getResponseBody().close();
        });

        server.createContext("/runLambda", (exchange) -> {
            try (exchange) {
                byte[] body = exchange.getRequestBody().readNBytes(SnippetValidator.MAX_SOURCE_BYTES + 1);
                LambdaResult res;
                int status = 200;
                if (body.length > SnippetValidator.MAX_SOURCE_BYTES) {
                    res = new LambdaResult(SnippetValidator.INVALID_SNIPPET, SnippetValidator.SIZE_ERROR);
                    status = 413;
                } else {
                    String source = new String(body, StandardCharsets.UTF_8);
                    String filename = exchange.getRequestHeaders().getFirst("X-Script-Filename");
                    String error = SnippetValidator.validate(filename == null ? "snippet.js" : filename, source);
                    if (error != null) {
                        res = new LambdaResult(SnippetValidator.INVALID_SNIPPET, error);
                        status = 400;
                    } else {
                        res = lambdaHandler.handleLambda(source);
                    }
                }
                byte[] serial = res.serialize().getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=UTF-8");
                exchange.sendResponseHeaders(status, serial.length);
                exchange.getResponseBody().write(serial);
            }
        });

        executor = Executors.newCachedThreadPool();
        server.setExecutor(executor);
        server.start();
    }

    /** The bound port, including the OS-selected port when constructed with 0. */
    public int getPort() {
        return server.getAddress().getPort();
    }

    @Override
    public void close() {
        server.stop(0);
        executor.shutdownNow();
    }
}
