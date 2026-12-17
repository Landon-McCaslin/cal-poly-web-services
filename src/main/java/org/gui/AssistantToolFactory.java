package org.gui;

import com.fasterxml.jackson.databind.JsonNode;
import org.communication.LambdaResult;
import org.communication.SnippetValidator;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Creates the allowlisted strategy associated with an assistant tool name.
 *
 * Updated by Landon McCaslin to clarify when connection approvals use the configured bearer token.
 *
 * @author Marshall Ramsey
 * @version 1.0.1
 */
final class AssistantToolFactory {
    private final Map<String, AssistantToolStrategy> tools;

    AssistantToolFactory(Switchboard switchboard, TransferHistory transferHistory) {
        Map<String, AssistantToolStrategy> registeredTools = new LinkedHashMap<>();
        register(registeredTools, "connect_server", new ConnectServerTool(switchboard, transferHistory));
        register(registeredTools, "disconnect_server", new DisconnectServerTool(switchboard, transferHistory));
        register(registeredTools, "upload_file", new UploadFileTool(switchboard, transferHistory));
        register(registeredTools, "download_file", new DownloadFileTool(switchboard, transferHistory));
        register(registeredTools, "run_lambda", new RunLambdaTool(switchboard, transferHistory));
        register(registeredTools, "check_history", new CheckHistoryTool(switchboard, transferHistory));
        tools = Map.copyOf(registeredTools);
    }

    AssistantToolStrategy create(String name) throws IOException {
        AssistantToolStrategy strategy = tools.get(name);
        if (strategy == null) {
            throw new IOException("Unsupported assistant tool: " + name);
        }
        return strategy;
    }

    private static void register(Map<String, AssistantToolStrategy> tools, String name,
                                 AssistantToolStrategy strategy) {
        tools.put(name, strategy);
    }

    private abstract static class BaseTool implements AssistantToolStrategy {
        protected final Switchboard switchboard;
        protected final TransferHistory transferHistory;

        BaseTool(Switchboard switchboard, TransferHistory transferHistory) {
            this.switchboard = switchboard;
            this.transferHistory = transferHistory;
        }

        protected void requireConnection() throws IOException {
            if (!switchboard.isConnected()) {
                throw new IOException("Connect to a server before requesting this action.");
            }
        }

        protected static String requiredText(JsonNode arguments, String name) throws IOException {
            JsonNode value = arguments.get(name);
            if (value == null || !value.isTextual() || value.asText().isBlank()) {
                throw new IOException("Tool argument " + name + " must be a non-empty string.");
            }
            return value.asText();
        }

        protected static int requiredInteger(JsonNode arguments, String name) throws IOException {
            JsonNode value = arguments.get(name);
            if (value == null || !value.canConvertToInt()) {
                throw new IOException("Tool argument " + name + " must be an integer.");
            }
            return value.intValue();
        }

        protected static boolean requiredBoolean(JsonNode arguments, String name) throws IOException {
            JsonNode value = arguments.get(name);
            if (value == null || !value.isBoolean()) {
                throw new IOException("Tool argument " + name + " must be a boolean.");
            }
            return value.booleanValue();
        }
    }

    /**
     * Previews and executes an approved assistant request to connect to a server.
     *
     * Updated by Landon McCaslin to clarify the endpoint match required to use the configured bearer token.
     *
     * @author Marshall Ramsey
     * @version 1.0.1
     */
    private static final class ConnectServerTool extends BaseTool {
        ConnectServerTool(Switchboard switchboard, TransferHistory transferHistory) {
            super(switchboard, transferHistory);
        }

        @Override
        public String approvalSummary(JsonNode arguments) throws IOException {
            String host = requiredText(arguments, "host");
            int port = requiredInteger(arguments, "port");
            boolean https = requiredBoolean(arguments, "https");
            if (port < 1 || port > 65535) {
                throw new IOException("Port must be between 1 and 65535.");
            }
            if (host.chars().anyMatch(character -> Character.isWhitespace(character)
                    || Character.isISOControl(character))
                    || host.matches(".*[/\\\\@?#].*")) {
                throw new IOException("Server host is invalid.");
            }
            try {
                URI target = new URI(https ? "https" : "http", null, host, port, null, null, null);
                return "Connect to " + target + ". The configured bearer token is used only if the "
                    + "destination exactly matches the Server tab settings.";
            } catch (URISyntaxException e) {
                throw new IOException("Server host is invalid.", e);
            }
        }

        @Override
        public String execute(JsonNode arguments, ExecutionContext context) throws IOException {
            return switchboard.serverConnect(requiredText(arguments, "host"),
                requiredInteger(arguments, "port"), requiredBoolean(arguments, "https"),
                context.connectionToken());
        }
    }

    private static final class DisconnectServerTool extends BaseTool {
        DisconnectServerTool(Switchboard switchboard, TransferHistory transferHistory) {
            super(switchboard, transferHistory);
        }

        @Override
        public String approvalSummary(JsonNode arguments) {
            return "Disconnect the current server session.";
        }

        @Override
        public String execute(JsonNode arguments, ExecutionContext context) {
            return switchboard.serverDisconnect("");
        }
    }

    private static final class UploadFileTool extends BaseTool {
        UploadFileTool(Switchboard switchboard, TransferHistory transferHistory) {
            super(switchboard, transferHistory);
        }

        @Override
        public String approvalSummary(JsonNode arguments) throws IOException {
            requireConnection();
            Path localPath = Path.of(requiredText(arguments, "local_path")).toAbsolutePath().normalize();
            String remotePath = requiredText(arguments, "remote_path");
            if (!Files.isRegularFile(localPath)) {
                throw new IOException("Upload source is not a regular file: " + localPath);
            }
            return "Upload local file:\n" + localPath + "\n\nTo remote path:\n/" + remotePath
                + "\n\nThe current Files-tab password will be used if set.";
        }

        @Override
        public String execute(JsonNode arguments, ExecutionContext context) throws Exception {
            requireConnection();
            Path localPath = Path.of(requiredText(arguments, "local_path")).toAbsolutePath().normalize();
            String remotePath = requiredText(arguments, "remote_path");
            switchboard.uploadRemoteFile(localPath, remotePath, context.filePassword());
            String result = "Uploaded " + localPath.getFileName() + " to /" + remotePath
                + " (" + Files.size(localPath) + " bytes).";
            transferHistory.record(result);
            return result;
        }
    }

    private static final class DownloadFileTool extends BaseTool {
        DownloadFileTool(Switchboard switchboard, TransferHistory transferHistory) {
            super(switchboard, transferHistory);
        }

        @Override
        public String approvalSummary(JsonNode arguments) throws IOException {
            requireConnection();
            String remotePath = requiredText(arguments, "remote_path");
            Path localPath = Path.of(requiredText(arguments, "local_path")).toAbsolutePath().normalize();
            return "Download remote path:\n/" + remotePath + "\n\nTo local file:\n" + localPath
                + (Files.exists(localPath) ? "\n\nThis will replace the existing local file." : "")
                + "\n\nThe current Files-tab password will be used if set.";
        }

        @Override
        public String execute(JsonNode arguments, ExecutionContext context) throws Exception {
            requireConnection();
            String remotePath = requiredText(arguments, "remote_path");
            Path localPath = Path.of(requiredText(arguments, "local_path")).toAbsolutePath().normalize();
            switchboard.downloadRemoteFile(remotePath, localPath, context.filePassword());
            String result = "Downloaded /" + remotePath + " to " + localPath
                + " (" + Files.size(localPath) + " bytes).";
            transferHistory.record(result);
            return result;
        }
    }

    private static final class RunLambdaTool extends BaseTool {
        RunLambdaTool(Switchboard switchboard, TransferHistory transferHistory) {
            super(switchboard, transferHistory);
        }

        @Override
        public String approvalSummary(JsonNode arguments) throws IOException {
            requireConnection();
            String source = requiredText(arguments, "source");
            String validationError = SnippetValidator.validate(source);
            if (validationError != null) {
                throw new IOException(validationError);
            }
            return "Run JavaScript on the currently connected server:\n\n" + source;
        }

        @Override
        public String execute(JsonNode arguments, ExecutionContext context) throws Exception {
            requireConnection();
            String source = requiredText(arguments, "source");
            String validationError = SnippetValidator.validate(source);
            if (validationError != null) {
                throw new IOException(validationError);
            }
            LambdaResult result = switchboard.runRemoteLambda(source);
            return "Return code: " + result.getReturnCode() + "\n" + result.getOutput();
        }
    }

    private static final class CheckHistoryTool extends BaseTool {
        CheckHistoryTool(Switchboard switchboard, TransferHistory transferHistory) {
            super(switchboard, transferHistory);
        }

        @Override
        public String approvalSummary(JsonNode arguments) {
            return "Read the latest database audit records and share them with the assistant service.";
        }

        @Override
        public String execute(JsonNode arguments, ExecutionContext context) {
            return switchboard.fileHistory();
        }
    }
}
