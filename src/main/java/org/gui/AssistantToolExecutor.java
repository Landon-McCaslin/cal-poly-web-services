package org.gui;

import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;

/**
 * Coordinates validation and dispatch of approved assistant tool calls.
 *
 * @author Marshall Ramsey
 * @version 1.0.0
 */
final class AssistantToolExecutor {
    private final AssistantToolFactory toolFactory;

    AssistantToolExecutor(Switchboard switchboard, TransferHistory transferHistory) {
        toolFactory = new AssistantToolFactory(switchboard, transferHistory);
    }

    String approvalSummary(AssistantProtocol.Event call) throws IOException {
        return toolFactory.create(call.toolName()).approvalSummary(requireArguments(call));
    }

    String execute(AssistantProtocol.Event call, String filePassword, String connectionToken) throws Exception {
        AssistantToolStrategy.ExecutionContext context =
            new AssistantToolStrategy.ExecutionContext(filePassword, connectionToken);
        return toolFactory.create(call.toolName()).execute(requireArguments(call), context);
    }

    private static JsonNode requireArguments(AssistantProtocol.Event call) throws IOException {
        if (call == null || call.arguments() == null || !call.arguments().isObject()) {
            throw new IOException("Assistant tool arguments are invalid.");
        }
        return call.arguments();
    }

}