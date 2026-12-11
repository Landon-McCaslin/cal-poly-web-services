package org.example;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.Executors;

import com.sun.net.httpserver.HttpServer;

/**
 * Server end of server-client communication.
 *
 * @author Evan Overman
 * @version 2.0.0
 */
public class CommunicatorServer {
    private static final int BACKLOCK = 256;

    private HttpServer server;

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
            String body = new String(exchange.getRequestBody().readAllBytes());
            LambdaResult res = lambdaHandler.handleLambda(body);
            byte[] serial = res.serialize().getBytes();
            exchange.sendResponseHeaders(200, serial.length);
            exchange.getResponseBody().write(serial);
            exchange.getResponseBody().flush();
            exchange.getResponseBody().close();
        });

        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
    }
}
