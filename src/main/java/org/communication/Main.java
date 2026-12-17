package org.communication;

import org.gui.GUI;
import javax.swing.SwingUtilities;

import org.storage.JdbcFileAccessStore;
import org.storage.LocalFileRequestHandler;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Launches the GUI by default and provides server, file-transfer, and JavaScript commands.
 *
 * Updated by Landon McCaslin to configure MySQL-backed file storage and support file-password options.
 *
 * @author Evan Overman
 * @version 2.1.0
 */
public class Main {
    public static void main(String[] args) throws Exception {
        String command = args.length == 0 ? "gui" : args[0];
        if (command.equals("gui")) {
            SwingUtilities.invokeAndWait(GUI::new);
            return;
        } else if (command.equals("server") && args.length <= 1) {
            JdbcFileAccessStore store = new JdbcFileAccessStore(
                env("CPWS_DB_URL", "jdbc:mysql://localhost:3306/cpws"),
                env("CPWS_DB_USER", "cpws"), requiredEnv("CPWS_DB_PASSWORD"));
            store.initializeSchema();
            long maxFileBytes = Long.parseLong(env("CPWS_MAX_FILE_BYTES",
                Long.toString(CommunicatorServer.DEFAULT_MAX_FILE_BYTES)));
            String auth = env("CPWS_REQUIRE_AUTH", "false");
            if (!auth.equalsIgnoreCase("true") && !auth.equalsIgnoreCase("false")) {
                throw new IllegalArgumentException("CPWS_REQUIRE_AUTH must be true or false");
            }
            Path storage = Path.of(env("CPWS_STORAGE_DIR", "storage"));
            LocalFileRequestHandler handler = new LocalFileRequestHandler(storage, store,
                Boolean.parseBoolean(auth), maxFileBytes);
            String bindAddress = env("CPWS_BIND_ADDRESS", "localhost");
            CommunicatorServer server = new CommunicatorServer(bindAddress,
                Integer.parseInt(env("CPWS_PORT", "8080")), handler, maxFileBytes);
            Runtime.getRuntime().addShutdownHook(new Thread(server::close));
            System.out.printf("Server listening on %s:%d; storage=%s; authorization=%s%n",
                bindAddress, server.getPort(), storage.toAbsolutePath(), auth);
        } else if (command.equals("run") && args.length == 2) {
            int exitCode;
            try {
                exitCode = runSnippet(Path.of(args[1]));
            } catch (IOException | IllegalArgumentException e) {
                System.err.println("Unable to run JavaScript: " + e.getMessage());
                exitCode = 1;
            }
            if (exitCode != 0) {
                System.exit(exitCode);
            }
        } else if ((command.equals("upload") || command.equals("download")) && args.length == 3) {
            try (Communicator client = newClient()) {
                String filePassword = System.getenv("CPWS_FILE_PASSWORD");
                if (command.equals("upload")) {
                    client.uploadFile(args[1], args[2], filePassword);
                    System.out.println("Uploaded " + args[1] + " to " + args[2]);
                } else {
                    byte[] contents = client.downloadFile(args[1], filePassword);
                    Files.write(Path.of(args[2]), contents);
                    System.out.println("Downloaded " + args[1] + " to " + args[2]);
                }
            }
        } else {
            System.err.println("Usage: java -jar target/cpws-1.0-SNAPSHOT.jar "
                + "[gui | server | run <local-script> | upload <local-path> <remote-path> | download <remote-path> <local-path>]");
            System.exit(2);
        }
    }

    private static int runSnippet(Path script) throws IOException, InterruptedException {
        byte[] bytes;
        try (InputStream input = Files.newInputStream(script)) {
            bytes = input.readNBytes(SnippetValidator.MAX_SOURCE_BYTES + 1);
        }
        if (bytes.length > SnippetValidator.MAX_SOURCE_BYTES) {
            System.err.println(SnippetValidator.SIZE_ERROR);
            return 1;
        }
        String source = new String(bytes, StandardCharsets.UTF_8);
        String error = SnippetValidator.validate(source);
        if (error != null) {
            System.err.println(error);
            return 1;
        }
        try (Communicator client = newClient()) {
            LambdaResult result = client.runLambda(source);
            if (result.getReturnCode() == GraalLambdaRequestHandler.SUCCESS) {
                System.out.print(result.getOutput());
                if (result.getOutput().isEmpty()) {
                    System.out.println("Execution succeeded.");
                }
                return 0;
            }
            System.err.println(result.getOutput());
            return 1;
        }
    }

    private static Communicator newClient() {
        String https = env("CPWS_HTTPS", "false");
        if (!https.equalsIgnoreCase("true") && !https.equalsIgnoreCase("false")) {
            throw new IllegalArgumentException("CPWS_HTTPS must be true or false");
        }
        return new Communicator(env("CPWS_HOST", "localhost"),
                Integer.parseInt(env("CPWS_PORT", "8080")), System.getenv("CPWS_TOKEN"),
                Boolean.parseBoolean(https));
    }

    private static String env(String key, String fallback) {
        String value = System.getenv(key);
        return value == null || value.isBlank() ? fallback : value;
    }

    private static String requiredEnv(String key) {
        String value = System.getenv(key);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Set " + key + " before starting the server");
        }
        return value;
    }
}
