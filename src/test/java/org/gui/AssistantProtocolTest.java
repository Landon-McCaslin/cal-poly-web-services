package org.gui;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AssistantProtocolTest {
    private final ObjectMapper json = new ObjectMapper();

    @Test
    void chatRequestIncludesTheAllowlistedToolsWithoutCredentials() throws Exception {
        String payload = AssistantProtocol.toJson(
            AssistantProtocol.chatRequest("client-1", "session-1", "request-1", "Check history", false));
        JsonNode request = json.readTree(payload);

        assertEquals("chat_request", request.get("type").asText());
        assertEquals("client-1", request.get("client_id").asText());
        assertEquals("session-1", request.get("session_id").asText());
        assertEquals("request-1", request.get("request_id").asText());
        assertEquals("Check history", request.get("message").asText());
        assertFalse(request.get("context").get("server_connected").asBoolean());
        assertEquals(6, request.get("tools").size());
        assertFalse(payload.contains("CPWS_TOKEN"));
        assertFalse(payload.contains("CPWS_FILE_PASSWORD"));
    }

    @Test
    void parsesToolCallWithStructuredArguments() throws Exception {
        AssistantProtocol.Event event = AssistantProtocol.parseEvent("""
            {"type":"tool_call","request_id":"r-1","tool_call_id":"t-1",
             "name":"run_lambda","arguments":{"source":"1 + 1"}}
            """);

        assertEquals("tool_call", event.type());
        assertEquals("r-1", event.requestId());
        assertEquals("t-1", event.toolCallId());
        assertEquals("run_lambda", event.toolName());
        assertEquals("1 + 1", event.arguments().get("source").asText());
    }

    @Test
    void rejectsUnsupportedTypesAndNonObjectArguments() {
        assertThrows(IOException.class, () -> AssistantProtocol.parseEvent(
            "{\"type\":\"shell\",\"request_id\":\"r-1\"}"));
        assertThrows(IOException.class, () -> AssistantProtocol.parseEvent(
            "{\"type\":\"tool_call\",\"request_id\":\"r-1\",\"tool_call_id\":\"t-1\","
                + "\"name\":\"run_lambda\",\"arguments\":[]}"));
    }

    @Test
    void toolResultUsesRequestAndCallIdentifiers() throws Exception {
        JsonNode result = json.readTree(AssistantProtocol.toJson(
            AssistantProtocol.toolResult("r-2", "t-3", "check_history", "ok", "No file history.")));

        assertEquals("tool_result", result.get("type").asText());
        assertEquals("r-2", result.get("request_id").asText());
        assertEquals("t-3", result.get("tool_call_id").asText());
        assertEquals("ok", result.get("status").asText());
        assertTrue(result.get("result").asText().contains("history"));
    }

    @Test
    void mqttSettingsRequireTlsWhenBrokerCredentialsAreSet() {
        assertThrows(IllegalArgumentException.class, () -> new AssistantMqttSettings(
            "tcp://localhost:1883", "assistant/request", "assistant/reply", "assistant/result",
            "cpws", "secret"));
        assertThrows(IllegalArgumentException.class, () -> new AssistantMqttSettings(
            "http://localhost:1883", "assistant/request", "assistant/reply", "assistant/result", "", ""));
        assertThrows(IllegalArgumentException.class, () -> new AssistantMqttSettings(
            "tcp://broker.example:1883", "assistant/request", "assistant/reply", "assistant/result", "", ""));
        new AssistantMqttSettings("tcp://localhost:1883", "assistant/request",
            "assistant/reply", "assistant/result", "", "");
        new AssistantMqttSettings("ssl://broker.example:8883", "assistant/request",
            "assistant/reply", "assistant/result", "cpws", "secret");
    }
}