package org.gui;

import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;

/**
 * Defines approval-preview and execution behavior for one assistant tool.
 *
 * @author Marshall Ramsey
 * @version 1.0.0
 */
interface AssistantToolStrategy {
    String approvalSummary(JsonNode arguments) throws IOException;

    String execute(JsonNode arguments, ExecutionContext context) throws Exception;

    record ExecutionContext(String filePassword, String connectionToken) {
    }
}