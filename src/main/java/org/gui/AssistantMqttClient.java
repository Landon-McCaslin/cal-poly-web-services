package org.gui;

import com.fasterxml.jackson.databind.JsonNode;
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken;
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Publishes assistant requests and receives replies over MQTT.
 *
 * @author Marshall Ramsey
 * @version 1.0.0
 */
final class AssistantMqttClient implements AutoCloseable {
    interface Listener {
        void connectionChanged(boolean connected, String detail);
        void event(AssistantProtocol.Event event);
        void error(String message);
    }

    private final AssistantMqttSettings settings;
    private final Listener listener;
    private final String clientId = "cpws-gui-" + UUID.randomUUID();
    private volatile MqttClient client;

    AssistantMqttClient(AssistantMqttSettings settings, Listener listener) {
        this.settings = settings;
        this.listener = listener;
    }

    void connect() throws MqttException {
        MqttClient candidate = new MqttClient(settings.brokerUri(), clientId, new MemoryPersistence());
        candidate.setCallback(new MqttCallbackExtended() {
            @Override
            public void connectComplete(boolean reconnect, String serverUri) {
                listener.connectionChanged(true, reconnect ? "MQTT reconnected." : "MQTT connected.");
            }

            @Override
            public void connectionLost(Throwable cause) {
                String detail = cause == null || cause.getMessage() == null
                    ? "MQTT connection lost." : "MQTT connection lost: " + cause.getMessage();
                listener.connectionChanged(false, detail);
            }

            @Override
            public void messageArrived(String topic, MqttMessage message) {
                try {
                    String payload = new String(message.getPayload(), StandardCharsets.UTF_8);
                    listener.event(AssistantProtocol.parseEvent(payload));
                } catch (Exception e) {
                    listener.error("Invalid assistant message: " + safeMessage(e));
                }
            }

            @Override
            public void deliveryComplete(IMqttDeliveryToken token) {
            }
        });

        MqttConnectOptions options = new MqttConnectOptions();
        options.setAutomaticReconnect(true);
        options.setCleanSession(true);
        options.setConnectionTimeout(10);
        options.setKeepAliveInterval(30);
        if (!settings.username().isBlank()) {
            options.setUserName(settings.username());
        }
        if (!settings.password().isBlank()) {
            options.setPassword(settings.password().toCharArray());
        }

        try {
            candidate.connect(options);
            candidate.subscribe(settings.responseTopic(), 1);
            client = candidate;
            listener.connectionChanged(true, "MQTT connected.");
        } catch (MqttException | RuntimeException e) {
            try {
                candidate.close();
            } catch (MqttException closeException) {
                e.addSuppressed(closeException);
            }
            throw e;
        }
    }

    void publishChat(String sessionId, String requestId, String message, boolean serverConnected) throws Exception {
        JsonNode payload = AssistantProtocol.chatRequest(clientId, sessionId, requestId, message, serverConnected);
        publish(settings.requestTopic(), AssistantProtocol.toJson(payload));
    }

    void publishToolResult(String requestId, String toolCallId, String toolName,
                           String status, String result) throws Exception {
        JsonNode payload = AssistantProtocol.toolResult(requestId, toolCallId, toolName, status, result);
        publish(settings.resultTopic(), AssistantProtocol.toJson(payload));
    }

    boolean isConnected() {
        MqttClient current = client;
        return current != null && current.isConnected();
    }

    private void publish(String topic, String payload) throws MqttException {
        MqttClient current = client;
        if (current == null || !current.isConnected()) {
            throw new IllegalStateException("MQTT assistant is not connected.");
        }
        MqttMessage message = new MqttMessage(payload.getBytes(StandardCharsets.UTF_8));
        message.setQos(1);
        current.publish(topic, message);
    }

    @Override
    public void close() {
        MqttClient current = client;
        client = null;
        if (current == null) {
            return;
        }
        try {
            if (current.isConnected()) {
                current.disconnect(1000);
            }
        } catch (MqttException e) {
            listener.error("Unable to disconnect MQTT client: " + safeMessage(e));
        } finally {
            try {
                current.close();
            } catch (MqttException e) {
                listener.error("Unable to close MQTT client: " + safeMessage(e));
            }
        }
    }

    private static String safeMessage(Exception exception) {
        return exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage();
    }
}