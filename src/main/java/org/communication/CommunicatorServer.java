package org.communication;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.storage.FileRequestContext;
import org.storage.FileTransferException;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Wrapper over HTTP server to make handling requests easier.
 *
 * Updated by Landon McCaslin to handle storage-backed transfers, bearer tokens, and file-password headers.
 *
 * @author Evan Overman
 * @version 2.1.0
 */
public class CommunicatorServer implements AutoCloseable {
    public static final long DEFAULT_MAX_FILE_BYTES = 10 * 1024 * 1024;
    private final HttpServer server;
    private final ExecutorService executor;

    public CommunicatorServer(int port, FileRequestHandler fileHandler) throws IOException {
        this("localhost", port, fileHandler, DEFAULT_MAX_FILE_BYTES);
    }

    public CommunicatorServer(String bindAddress, int port, FileRequestHandler fileHandler,
                              long maxUploadBytes) throws IOException {
        this(bindAddress, port, fileHandler, maxUploadBytes, new GraalLambdaRequestHandler());
    }

    public CommunicatorServer(String bindAddress, int port, FileRequestHandler fileHandler,
                              long maxUploadBytes, LambdaRequestHandler lambdaHandler) throws IOException {
        if (maxUploadBytes < 0 || maxUploadBytes >= Integer.MAX_VALUE) {
            throw new IllegalArgumentException("File size limit must be between 0 and 2147483646 bytes");
        }
        server = HttpServer.create(new InetSocketAddress(bindAddress, port), 256);
        executor = Executors.newFixedThreadPool(16);
        server.createContext("/fileDownload", exchange ->
            handle(exchange, fileHandler, false, (int) maxUploadBytes));
        server.createContext("/fileUpload", exchange ->
            handle(exchange, fileHandler, true, (int) maxUploadBytes));
        server.createContext("/runLambda", exchange -> handleLambda(exchange, lambdaHandler));
        server.setExecutor(executor);
        server.start();
    }

    public int getPort() {
        return server.getAddress().getPort();
    }

    private void handleLambda(HttpExchange exchange, LambdaRequestHandler handler) throws IOException {
        try (exchange) {
            int status = 200;
            LambdaResult result;
            if (!exchange.getRequestURI().getPath().equals("/runLambda")) {
                status = 404;
                result = new LambdaResult(SnippetValidator.INVALID_SNIPPET, "Unknown lambda endpoint.");
            } else if (!exchange.getRequestMethod().equals("PUT")) {
                status = 405;
                exchange.getResponseHeaders().set("Allow", "PUT");
                result = new LambdaResult(SnippetValidator.INVALID_SNIPPET, "Use PUT to submit JavaScript.");
            } else {
                byte[] body = exchange.getRequestBody().readNBytes(SnippetValidator.MAX_SOURCE_BYTES + 1);
                if (body.length > SnippetValidator.MAX_SOURCE_BYTES) {
                    status = 413;
                    result = new LambdaResult(SnippetValidator.INVALID_SNIPPET, SnippetValidator.SIZE_ERROR);
                } else {
                    String source = new String(body, StandardCharsets.UTF_8);
                    String error = SnippetValidator.validate(source);
                    if (error != null) {
                        status = 400;
                        result = new LambdaResult(SnippetValidator.INVALID_SNIPPET, error);
                    } else {
                        result = handler.handleLambda(source);
                    }
                }
            }
            byte[] response = result.serialize().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
            exchange.getResponseHeaders().set("Cache-Control", "no-store");
            exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
            exchange.sendResponseHeaders(status, response.length);
            exchange.getResponseBody().write(response);
        }
    }

    private void handle(HttpExchange exchange, FileRequestHandler handler, boolean upload, int maxBytes)
            throws IOException {
        try (exchange) {
            byte[] response;
            int status = 200;
            char[] password = null;
            try {
                String prefix = upload ? "/fileUpload/" : "/fileDownload/";
                String requestPath = exchange.getRequestURI().getPath();
                if (!requestPath.startsWith(prefix)) {
                    throw new FileTransferException(404, "Unknown file endpoint");
                }
                String method = upload ? "PUT" : "GET";
                if (!method.equals(exchange.getRequestMethod())) {
                    exchange.getResponseHeaders().set("Allow", method);
                    throw new FileTransferException(405, "Method not allowed");
                }
                String path = requestPath.substring(prefix.length());
                if (path.isEmpty()) {
                    throw new FileTransferException(400, "A file path is required");
                }
                FileRequestContext context = requestContext(exchange);
                password = FilePasswordHeader.decode(exchange.getRequestHeaders().get(FilePasswordHeader.NAME));
                if (upload) {
                    String contentLength = exchange.getRequestHeaders().getFirst("Content-Length");
                    if (contentLength != null) {
                        try {
                            long length = Long.parseLong(contentLength);
                            if (length < 0) {
                                throw new NumberFormatException();
                            }
                            if (length > maxBytes) {
                                throw new FileTransferException(413, "File exceeds the size limit");
                            }
                        } catch (NumberFormatException e) {
                            throw new FileTransferException(400, "Invalid Content-Length");
                        }
                    }
                    byte[] contents = exchange.getRequestBody().readNBytes(maxBytes + 1);
                    if (contents.length > maxBytes) {
                        throw new FileTransferException(413, "File exceeds the size limit");
                    }
                    handler.handleUploadRequest(path, contents, context, password);
                    response = new byte[0];
                } else {
                    response = handler.handleDownloadRequest(path, context, password);
                }
                exchange.getResponseHeaders().set("Content-Type", "application/octet-stream");
            } catch (FileTransferException e) {
                status = e.statusCode();
                response = e.getMessage().getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
            } catch (IOException | RuntimeException e) {
                status = 500;
                response = "File transfer failed".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
            } finally {
                if (password != null) {
                    Arrays.fill(password, '\0');
                }
            }
            exchange.getResponseHeaders().set("Cache-Control", "no-store");
            exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
            exchange.sendResponseHeaders(status, response.length == 0 ? -1 : response.length);
            if (response.length != 0) {
                exchange.getResponseBody().write(response);
            }
        }
    }

    private static FileRequestContext requestContext(HttpExchange exchange) throws FileTransferException {
        String tokenHash = null;
        var headers = exchange.getRequestHeaders().get("Authorization");
        if (headers != null) {
            if (headers.size() != 1 || !headers.getFirst().matches("(?i:Bearer) [A-Za-z0-9._~+/=-]+")) {
                throw new FileTransferException(400, "Expected a single Bearer authorization token");
            }
            String token = headers.getFirst().substring(7);
            try {
                tokenHash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
            } catch (NoSuchAlgorithmException e) {
                throw new IllegalStateException("SHA-256 is unavailable", e);
            }
        }
        return new FileRequestContext(tokenHash, exchange.getRemoteAddress().getAddress().getHostAddress());
    }

    @Override
    public void close() {
        server.stop(0);
        executor.shutdownNow();
    }
}
