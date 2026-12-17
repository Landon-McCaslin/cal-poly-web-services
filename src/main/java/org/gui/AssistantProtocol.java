package org.gui;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.util.UUID;

/**
 * MQTT bridge contract: chat_request includes client_id, session_id, request_id,
 * message, context.server_connected, and tools. Reply events use request_id and
 * one of assistant_message (text), tool_call (tool_call_id, name, arguments),
 * complete, or error (message). tool_result includes request_id, tool_call_id,
 * name, status, and result. Broker credentials and application secrets are not
 * part of these payloads.
 *
 * Updated by Landon McCaslin to describe when the configured bearer token is used for assistant connections.
 *
 * @author Marshall Ramsey
 * @version 1.0.1
 */
final class AssistantProtocol {
    private static final ObjectMapper JSON = new ObjectMapper();

    private AssistantProtocol() {
    }

    static String newId() {
        return UUID.randomUUID().toString();
    }

    static ObjectNode chatRequest(String clientId, String sessionId, String requestId,
                                  String message, boolean serverConnected) {
        ObjectNode request = JSON.createObjectNode();
        request.put("type", "chat_request");
        request.put("client_id", clientId);
        request.put("session_id", sessionId);
        request.put("request_id", requestId);
        request.put("message", message);
        ObjectNode context = JSON.createObjectNode();
        context.put("server_connected", serverConnected);
        request.set("context", context);
        request.set("tools", toolDefinitions());
        return request;
    }

    static ObjectNode toolResult(String requestId, String toolCallId, String toolName,
                                 String status, String result) {
        ObjectNode response = JSON.createObjectNode();
        response.put("type", "tool_result");
        response.put("request_id", requestId);
        response.put("tool_call_id", toolCallId);
        response.put("name", toolName);
        response.put("status", status);
        response.put("result", result);
        return response;
    }

    static Event parseEvent(String payload) throws IOException {
        JsonNode root = JSON.readTree(payload);
        if (root == null || !root.isObject()) {
            throw new IOException("MQTT message must be a JSON object.");
        }
        String type = requiredText(root, "type");
        String requestId = requiredText(root, "request_id");
        return switch (type) {
            case "assistant_message" -> new Event(type, requestId, requiredText(root, "text"),
                null, null, null);
            case "tool_call" -> {
                JsonNode arguments = root.get("arguments");
                if (arguments == null || !arguments.isObject()) {
                    throw new IOException("Tool call arguments must be a JSON object.");
                }
                yield new Event(type, requestId, null, requiredText(root, "tool_call_id"),
                    requiredText(root, "name"), arguments.deepCopy());
            }
            case "complete" -> new Event(type, requestId, null, null, null, null);
            case "error" -> new Event(type, requestId,
                root.hasNonNull("message") ? root.get("message").asText() : "Agent request failed.",
                null, null, null);
            default -> throw new IOException("Unsupported assistant message type: " + type);
        };
    }

    static String toJson(JsonNode node) throws IOException {
        return JSON.writeValueAsString(node);
    }

    private static String requiredText(JsonNode node, String name) throws IOException {
        JsonNode value = node.get(name);
        if (value == null || !value.isTextual() || value.asText().isBlank()) {
            throw new IOException("MQTT message is missing a valid " + name + ".");
        }
        return value.asText();
    }

    private static ArrayNode toolDefinitions() {
        ArrayNode tools = JSON.createArrayNode();
        tools.add(tool("connect_server", "Connect after approval. The GUI uses the configured bearer token only for the exact Server-tab endpoint; never provide credentials.",
            properties(property("host", "string"), property("port", "integer"),
                property("https", "boolean")),
            required("host", "port", "https")));
        tools.add(tool("disconnect_server", "Disconnect from the current server after user approval.",
            JSON.createObjectNode(), required()));
        tools.add(tool("upload_file", "Upload a local file after user approval.",
            properties(property("local_path", "string"), property("remote_path", "string")),
            required("local_path", "remote_path")));
        tools.add(tool("download_file", "Download a remote file to a local path after user approval.",
            properties(property("remote_path", "string"), property("local_path", "string")),
            required("remote_path", "local_path")));
        tools.add(tool("run_lambda", "Run JavaScript on the connected server after user approval.",
            property("source", "string"), required("source")));
        tools.add(tool("check_history", "Read the configured database audit history after user approval.",
            JSON.createObjectNode(), required()));
        return tools;
    }

    private static ObjectNode tool(String name, String description, ObjectNode properties,
                                   ArrayNode required) {
        ObjectNode tool = JSON.createObjectNode();
        tool.put("name", name);
        tool.put("description", description);
        ObjectNode parameters = JSON.createObjectNode();
        parameters.put("type", "object");
        parameters.put("additionalProperties", false);
        parameters.set("properties", properties);
        parameters.set("required", required);
        tool.set("parameters", parameters);
        return tool;
    }

    private static ObjectNode property(String name, String type) {
        ObjectNode property = JSON.createObjectNode();
        property.put("type", type);
        return property(name, property);
    }

    private static ObjectNode property(String name, ObjectNode value) {
        ObjectNode properties = JSON.createObjectNode();
        properties.set(name, value);
        return properties;
    }

    private static ObjectNode properties(ObjectNode... values) {
        ObjectNode properties = JSON.createObjectNode();
        for (ObjectNode value : values) {
            properties.setAll(value);
        }
        return properties;
    }

    private static ArrayNode required(String... names) {
        ArrayNode required = JSON.createArrayNode();
        for (String name : names) {
            required.add(name);
        }
        return required;
    }

    record Event(String type, String requestId, String text, String toolCallId,
                 String toolName, JsonNode arguments) {
    }
}
