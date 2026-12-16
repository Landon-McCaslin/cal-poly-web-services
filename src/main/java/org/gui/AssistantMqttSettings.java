package org.gui;

import java.net.URI;

/**
 * Holds validated MQTT broker credentials and topic settings.
 *
 * @author Marshall Ramsey
 * @version 1.0.0
 */
record AssistantMqttSettings(String brokerUri, String requestTopic, String responseTopic,
                             String resultTopic, String username, String password) {
    AssistantMqttSettings {
        requireValue(brokerUri, "MQTT broker URI");
        requireTopic(requestTopic, "request topic", false);
        requireTopic(responseTopic, "response topic", true);
        requireTopic(resultTopic, "result topic", false);
        username = username == null ? "" : username;
        password = password == null ? "" : password;

        URI broker = URI.create(brokerUri);
        String scheme = broker.getScheme();
        if (!"tcp".equals(scheme) && !"ssl".equals(scheme)
                && !"ws".equals(scheme) && !"wss".equals(scheme)) {
            throw new IllegalArgumentException("MQTT broker URI must use tcp://, ssl://, ws://, or wss://.");
        }
        String host = broker.getHost();
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("MQTT broker URI must include a host.");
        }
        String normalizedHost = host.replace("[", "").replace("]", "").toLowerCase(java.util.Locale.ROOT);
        boolean loopback = normalizedHost.equals("localhost") || normalizedHost.equals("::1")
            || normalizedHost.startsWith("127.");
        if (!loopback && !"ssl".equals(scheme) && !"wss".equals(scheme)) {
            throw new IllegalArgumentException("Remote MQTT brokers require ssl:// or wss:// transport.");
        }
        if ((!username.isBlank() || !password.isBlank())
                && !"ssl".equals(scheme) && !"wss".equals(scheme)) {
            throw new IllegalArgumentException("MQTT credentials require an ssl:// or wss:// broker URI.");
        }
    }

    private static void requireValue(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(label + " is required.");
        }
    }

    private static void requireTopic(String topic, String label, boolean allowFilter) {
        requireValue(topic, "MQTT " + label);
        if (topic.startsWith("/") || topic.contains(" ")
                || (!allowFilter && (topic.contains("+") || topic.contains("#")))) {
            throw new IllegalArgumentException("Invalid MQTT " + label + ".");
        }
    }
}