package org.gui;

import org.communication.Communicator;
import org.communication.LambdaResult;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;

/**
 * Coordinates GUI operations with the active communicator and database history.
 *
 * @author Marshall Ramsey
 * @version 1.0.0
 */
public class Switchboard {

    private Communicator communicator;
    private String connectedHost = "";
    private int connectedPort;
    private boolean https;
    private boolean bearerTokenConfigured;

    private final CopyOnWriteArrayList<ServerConnectionListener> connectionListeners =
            new CopyOnWriteArrayList<>();

    public String serverConnect(String string) {
        disconnectCommunicator();

        if (string == null || string.isBlank()) {
            notifyConnectionChanged(false, "");
            return "Server address is required.";
        }

        try {
            String address = string.trim();
            boolean useHttps = httpsFromEnvironment();
            String host;
            int port;

            if (address.startsWith("http://") || address.startsWith("https://")) {
                java.net.URI uri = java.net.URI.create(address);
                host = uri.getHost();
                useHttps = "https".equalsIgnoreCase(uri.getScheme());
                port = uri.getPort() > 0
                    ? uri.getPort()
                    : (useHttps ? 443 : 80);
            } else {
                String hostAndPort = address;
                int separator = hostAndPort.lastIndexOf(':');
                if (separator > 0 && separator < hostAndPort.length() - 1
                        && hostAndPort.indexOf(':') == separator) {
                    host = hostAndPort.substring(0, separator);
                    port = Integer.parseInt(hostAndPort.substring(separator + 1));
                } else {
                    host = hostAndPort;
                    port = portFromEnvironment();
                }
            }

            return createCommunicator(host, port, useHttps, System.getenv("CPWS_TOKEN"));
        } catch (RuntimeException e) {
            return connectionFailure("Unable to connect: " + e.getMessage());
        }
    }

    public String serverConnect(String host, int port, boolean useHttps, String bearerToken) {
        disconnectCommunicator();
        return createCommunicator(host, port, useHttps, bearerToken);
    }

    private String createCommunicator(String host, int port, boolean useHttps, String bearerToken) {
        if (host == null || host.isBlank()) {
            return connectionFailure("Server address is required.");
        }
        if (port < 1 || port > 65535) {
            return connectionFailure("Port must be between 1 and 65535.");
        }

        try {
            connectedHost = host.trim();
            connectedPort = port;
            https = useHttps;
            bearerTokenConfigured = bearerToken != null && !bearerToken.isBlank();
            communicator = new Communicator(connectedHost, connectedPort, bearerToken, https);
            String result = "Connected to " + displayAddress();
            System.out.println(result);
            notifyConnectionChanged(true, displayAddress());
            return result;
        } catch (RuntimeException e) {
            return connectionFailure("Unable to connect: " + e.getMessage());
        }
    }

    private String connectionFailure(String message) {
        disconnectCommunicator();
        notifyConnectionChanged(false, "");
        System.out.println(message);
        return message;
    }

    public String serverDisconnect(String string) {
        disconnectCommunicator();
        String result = "Disconnected";
        if (string != null && !string.isBlank()) {
            result += " from " + string;
        }
        System.out.println(result);
        notifyConnectionChanged(false, "");
        return result;
    }

    public String serverDisplayInfo() {
        String information = communicator == null
            ? "Disconnected"
            : "Connected to " + displayAddress()
                + "; bearer token " + (bearerTokenConfigured ? "set" : "not set")
                + "; file password " + (System.getenv("CPWS_FILE_PASSWORD") == null ? "not set" : "set")
                + "; HTTPS " + (https ? "enabled" : "disabled");
        System.out.println(information);
        return information;
    }

    public String lambdaRun(String string) {
        if (communicator == null) {
            return "Not connected to a server.";
        }
        if (string == null || string.isBlank()) {
            return "JavaScript source is required.";
        }

        try {
            LambdaResult result = communicator.runLambda(string);
            String output = result.getOutput();
            if (output == null || output.isBlank()) {
                output = result.getReturnCode() == 0
                    ? "Execution succeeded."
                    : "Execution failed with code " + result.getReturnCode() + ".";
            }
            System.out.println(output);
            return output;
        } catch (IOException | InterruptedException e) {
            Thread.currentThread().interrupt();
            String result = "Unable to run lambda: " + e.getMessage();
            System.out.println(result);
            return result;
        }
    }

    public String fileUpload(String string) {
        if (communicator == null) {
            return "Not connected to a server.";
        }

        String[] paths = splitTwoPaths(string);
        if (paths == null) {
            return "Usage: upload <local-path> <remote-path>";
        }

        try {
            communicator.uploadFile(paths[0], paths[1], System.getenv("CPWS_FILE_PASSWORD"));
            String result = "Uploaded " + paths[0] + " to " + paths[1];
            System.out.println(result);
            return result;
        } catch (IOException | InterruptedException e) {
            Thread.currentThread().interrupt();
            String result = "Upload failed: " + e.getMessage();
            System.out.println(result);
            return result;
        }
    }

    public String fileDownload(String string) {
        if (communicator == null) {
            return "Not connected to a server.";
        }

        String[] paths = splitTwoPaths(string);
        if (paths == null) {
            return "Usage: download <remote-path> <local-path>";
        }

        try {
            byte[] contents = communicator.downloadFile(paths[0], System.getenv("CPWS_FILE_PASSWORD"));
            Path destination = Path.of(paths[1]);
            Path parent = destination.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.write(destination, contents);
            String result = "Downloaded " + paths[0] + " to " + paths[1];
            System.out.println(result);
            return result;
        } catch (IOException | InterruptedException e) {
            Thread.currentThread().interrupt();
            String result = "Download failed: " + e.getMessage();
            System.out.println(result);
            return result;
        }
    }

    public boolean isConnected() {
        return communicator != null;
    }

    public LambdaResult runRemoteLambda(String source) throws IOException, InterruptedException {
        return requireCommunicator().runLambda(source);
    }

    public void uploadRemoteFile(Path localPath, String remotePath, String password)
            throws IOException, InterruptedException {
        requireCommunicator().uploadFile(localPath.toString(), remotePath, password);
    }

    public void downloadRemoteFile(String remotePath, Path destination, String password)
            throws IOException, InterruptedException {
        byte[] contents = requireCommunicator().downloadFile(remotePath, password);
        Path absoluteDestination = destination.toAbsolutePath();
        Path parent = absoluteDestination.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.write(absoluteDestination, contents);
    }

    private Communicator requireCommunicator() throws IOException {
        if (communicator == null) {
            throw new IOException("Not connected to a server.");
        }
        return communicator;
    }

    public String fileDelete(String string) {
        if (string == null || string.isBlank()) {
            return "A remote file path is required.";
        }

        String relative = string.trim().replace('\\', '/');
        try {
            Path root = storageRoot();
            Path file = root.resolve(relative).normalize();
            if (!file.startsWith(root) || relative.isEmpty() || relative.startsWith("/")) {
                return "Invalid file path.";
            }
            if (Files.deleteIfExists(file)) {
                String result = "Deleted " + relative;
                System.out.println(result);
                return result;
            }
            return "File not found: " + relative;
        } catch (IOException | RuntimeException e) {
            String result = "Delete failed: " + e.getMessage();
            System.out.println(result);
            return result;
        }
    }

    public String[] fileList() {
        try {
            Path root = storageRoot();
            if (!Files.exists(root)) {
                return new String[0];
            }
            List<String> files = new ArrayList<>();
            try (Stream<Path> paths = Files.walk(root)) {
                paths.filter(Files::isRegularFile).forEach(path -> {
                    files.add(root.relativize(path).toString().replace('\\', '/'));
                });
            }
            files.sort(String::compareTo);
            String[] outList = files.toArray(String[]::new);
            for (String file : outList) {
                System.out.println(file);
            }
            return outList;
        } catch (IOException | RuntimeException e) {
            String message = "Unable to list files: " + e.getMessage();
            System.out.println(message);
            return new String[] { message };
        }
    }

    public String fileHistory() {
        String jdbcUrl = environment("CPWS_DB_URL", "jdbc:mysql://localhost:3306/cpws");
        String dbUser = environment("CPWS_DB_USER", "cpws");
        String dbPassword = System.getenv("CPWS_DB_PASSWORD");
        if (dbPassword == null || dbPassword.isBlank()) {
            String result = "File history is unavailable: CPWS_DB_PASSWORD is not set.";
            System.out.println(result);
            return result;
        }

        Properties properties = new Properties();
        properties.setProperty("user", dbUser);
        properties.setProperty("password", dbPassword);
        properties.setProperty("connectTimeout", "5000");
        properties.setProperty("socketTimeout", "5000");

        try (Connection connection = DriverManager.getConnection(jdbcUrl, properties);
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT id, file_path, operation, status_code, byte_count, started_at, completed_at "
                 + "FROM file_access_log ORDER BY id DESC LIMIT 50")) {
            StringBuilder history = new StringBuilder();
            while (result.next()) {
                if (!history.isEmpty()) {
                    history.append('\n');
                }
                history.append(result.getLong("id"))
                    .append(" | ").append(result.getString("file_path"))
                    .append(" | ").append(result.getString("operation"))
                    .append(" | status=").append(result.getObject("status_code"))
                    .append(" | bytes=").append(result.getObject("byte_count"))
                    .append(" | started=").append(result.getTimestamp("started_at"))
                    .append(" | completed=").append(result.getTimestamp("completed_at"));
            }
            String resultText = history.isEmpty() ? "No file history." : history.toString();
            System.out.println(resultText);
            return resultText;
        } catch (SQLException e) {
            String result = "Unable to read file history: " + e.getMessage();
            System.out.println(result);
            return result;
        }
    }

    private void disconnectCommunicator() {
        if (communicator != null) {
            communicator.close();
            communicator = null;
        }
        connectedHost = "";
        connectedPort = 0;
        https = false;
        bearerTokenConfigured = false;
    }

    private String displayAddress() {
        return connectedHost + ":" + connectedPort + (https ? " (HTTPS)" : " (HTTP)");
    }

    private int portFromEnvironment() {
        return Integer.parseInt(environment("CPWS_PORT", "8080"));
    }

    private boolean httpsFromEnvironment() {
        String value = environment("CPWS_HTTPS", "false");
        if (!value.equalsIgnoreCase("true") && !value.equalsIgnoreCase("false")) {
            throw new IllegalArgumentException("CPWS_HTTPS must be true or false");
        }
        return Boolean.parseBoolean(value);
    }

    private Path storageRoot() throws IOException {
        return Path.of(environment("CPWS_STORAGE_DIR", "storage")).toRealPath();
    }

    private static String environment(String key, String fallback) {
        String value = System.getenv(key);
        return value == null || value.isBlank() ? fallback : value;
    }

    private static String[] splitTwoPaths(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        int separator = trimmed.indexOf(" | ");
        if (separator < 0) {
            separator = trimmed.indexOf(',');
        }
        if (separator >= 0) {
            String[] parts = trimmed.split("\\s*[|,]\s*", 2);
            if (parts.length == 2 && !parts[0].isBlank() && !parts[1].isBlank()) {
                return parts;
            }
        }

        String[] parts = trimmed.split("\\s+", 2);
        if (parts.length == 2) {
            return parts;
        }

        return null;
    }

    public void addConnectionListener(ServerConnectionListener listener) {
        if (listener == null) {
            throw new IllegalArgumentException("Connection listener is required.");
        }
        connectionListeners.addIfAbsent(listener);
        listener.connectionChanged(communicator != null,
            communicator == null ? "" : displayAddress());
    }

    public void removeConnectionListener(ServerConnectionListener listener) {
        if (listener != null) {
            connectionListeners.remove(listener);
        }
    }

    private void notifyConnectionChanged(boolean connected, String server) {
        for (ServerConnectionListener listener : connectionListeners) {
            listener.connectionChanged(connected, server);
        }
    }
}
