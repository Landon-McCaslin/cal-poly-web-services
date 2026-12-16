package org.gui;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.border.EmptyBorder;
import org.eclipse.paho.client.mqttv3.MqttException;

import java.awt.BorderLayout;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.GraphicsConfiguration;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutionException;

/**
 * Displays assistant chat, manages MQTT state, and requests approval for tool actions.
 *
 * @author Marshall Ramsey
 * @version 1.0.0
 */
final class AssistantWindow extends JDialog {
    private static final int MAX_MESSAGE_CHARS = 8000;
    private static final int MAX_TOOL_CALLS_PER_REQUEST = 20;

    private final JFrame owner;
    private final Switchboard switchboard;
    private final ServerPanel serverPanel;
    private final FileWorkspacePanel filesPanel;
    private final AssistantToolExecutor toolExecutor;
    private final String sessionId = UUID.randomUUID().toString();
    private final JTextField brokerUriField = new JTextField(environment("CPWS_MQTT_URI", "tcp://localhost:1883"));
    private final JTextField requestTopicField = new JTextField(
        environment("CPWS_MQTT_REQUEST_TOPIC", "cpws/assistant/request"));
    private final JTextField responseTopicField = new JTextField(
        environment("CPWS_MQTT_RESPONSE_TOPIC", "cpws/assistant/response"));
    private final JTextField resultTopicField = new JTextField(
        environment("CPWS_MQTT_RESULT_TOPIC", "cpws/assistant/tool-result"));
    private final JTextArea conversationArea = new JTextArea();
    private final JTextArea messageArea = new JTextArea(3, 32);
    private final JLabel statusLabel = new JLabel("MQTT disconnected.");
    private final JButton connectionButton = new JButton("Connect");
    private final JButton sendButton = new JButton("Send");
    private final Set<String> handledToolCallIds = new LinkedHashSet<>();
    private final ComponentAdapter ownerMovementListener = new ComponentAdapter() {
        @Override
        public void componentMoved(ComponentEvent event) {
            reposition();
        }

        @Override
        public void componentResized(ComponentEvent event) {
            reposition();
        }
    };

    private AssistantMqttClient mqttClient;
    private String activeRequestId;
    private boolean connecting;
    private boolean agentCompleted;
    private int toolCallsInProgress;

    AssistantWindow(JFrame owner, Switchboard switchboard, ServerPanel serverPanel,
                    FileWorkspacePanel filesPanel, TransferHistory transferHistory) {
        super(owner, "CPWS Assistant", Dialog.ModalityType.MODELESS);
        this.owner = owner;
        this.switchboard = switchboard;
        this.filesPanel = filesPanel;
        this.serverPanel = serverPanel;
        toolExecutor = new AssistantToolExecutor(switchboard, transferHistory);
        buildView();
        setDefaultCloseOperation(HIDE_ON_CLOSE);
        setSize(460, 560);
        setMinimumSize(new Dimension(360, 420));
        owner.addComponentListener(ownerMovementListener);
    }

    private void buildView() {
        JPanel root = new JPanel(new BorderLayout(0, 10));
        root.setBackground(GuiSupport.BACKGROUND);
        root.setBorder(new EmptyBorder(12, 12, 12, 12));

        JPanel connectionSettings = new JPanel(new GridLayout(5, 2, 8, 7));
        connectionSettings.setOpaque(false);
        addSetting(connectionSettings, "Broker URI", brokerUriField);
        addSetting(connectionSettings, "Request topic", requestTopicField);
        addSetting(connectionSettings, "Reply topic", responseTopicField);
        addSetting(connectionSettings, "Tool result topic", resultTopicField);
        statusLabel.setForeground(GuiSupport.MUTED);
        connectionSettings.add(statusLabel);
        connectionSettings.add(connectionButton);
        root.add(connectionSettings, BorderLayout.NORTH);

        conversationArea.setEditable(false);
        conversationArea.setLineWrap(true);
        conversationArea.setWrapStyleWord(true);
        conversationArea.setBackground(GuiSupport.PANEL);
        conversationArea.setForeground(GuiSupport.TEXT);
        conversationArea.setCaretColor(GuiSupport.TEXT);
        conversationArea.setBorder(new EmptyBorder(10, 10, 10, 10));
        JScrollPane conversationScrollPane = new JScrollPane(conversationArea);
        conversationScrollPane.setBorder(BorderFactory.createLineBorder(GuiSupport.BORDER));
        conversationScrollPane.getViewport().setBackground(GuiSupport.PANEL);
        root.add(conversationScrollPane, BorderLayout.CENTER);

        messageArea.setLineWrap(true);
        messageArea.setWrapStyleWord(true);
        messageArea.setBackground(GuiSupport.PANEL);
        messageArea.setForeground(GuiSupport.TEXT);
        messageArea.setCaretColor(GuiSupport.TEXT);
        messageArea.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(GuiSupport.BORDER), new EmptyBorder(8, 9, 8, 9)));
        JPanel composer = new JPanel(new BorderLayout(8, 0));
        composer.setOpaque(false);
        composer.add(new JScrollPane(messageArea), BorderLayout.CENTER);
        sendButton.setBackground(GuiSupport.SUCCESS);
        sendButton.setForeground(GuiSupport.BACKGROUND);
        sendButton.setFocusPainted(false);
        composer.add(sendButton, BorderLayout.EAST);
        root.add(composer, BorderLayout.SOUTH);

        styleSettings();
        connectionButton.addActionListener(event -> toggleConnection());
        sendButton.addActionListener(event -> sendMessage());
        messageArea.getInputMap(JComponent.WHEN_FOCUSED).put(
            KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.CTRL_DOWN_MASK), "send-assistant-message");
        messageArea.getActionMap().put("send-assistant-message", new AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent event) {
                sendMessage();
            }
        });
        setContentPane(root);
        updateControls();
    }

    private void addSetting(JPanel panel, String labelText, JTextField field) {
        JLabel label = new JLabel(labelText);
        label.setForeground(GuiSupport.MUTED);
        GuiSupport.styleInput(field);
        panel.add(label);
        panel.add(field);
    }

    private void styleSettings() {
        connectionButton.setBackground(GuiSupport.PANEL);
        connectionButton.setForeground(GuiSupport.TEXT);
        connectionButton.setFocusPainted(false);
        connectionButton.setBorder(new EmptyBorder(7, 10, 7, 10));
    }

    void toggle() {
        if (isVisible()) {
            setVisible(false);
            return;
        }
        showWindow();
    }

    void showWindow() {
        reposition();
        setVisible(true);
        toFront();
        messageArea.requestFocusInWindow();
    }

    void shutdown() {
        owner.removeComponentListener(ownerMovementListener);
        AssistantMqttClient client = mqttClient;
        mqttClient = null;
        if (client != null) {
            client.close();
        }
        dispose();
    }

    private void reposition() {
        if (owner == null) {
            return;
        }
        GraphicsConfiguration configuration = owner.getGraphicsConfiguration();
        Rectangle bounds = configuration.getBounds();
        Insets insets = Toolkit.getDefaultToolkit().getScreenInsets(configuration);
        int usableX = bounds.x + insets.left;
        int usableY = bounds.y + insets.top;
        int usableWidth = bounds.width - insets.left - insets.right;
        int usableHeight = bounds.height - insets.top - insets.bottom;
        int width = Math.min(460, Math.max(360, usableWidth - 24));
        int height = Math.min(560, Math.max(420, usableHeight - 24));
        setSize(width, height);
        setLocation(usableX + usableWidth - width - 12, usableY + usableHeight - height - 12);
    }

    private void toggleConnection() {
        if (connecting) {
            return;
        }
        if (mqttClient != null) {
            disconnect();
        } else {
            connect();
        }
    }

    private void connect() {
        AssistantMqttSettings settings;
        try {
            settings = new AssistantMqttSettings(brokerUriField.getText().trim(),
                requestTopicField.getText().trim(), responseTopicField.getText().trim(),
                resultTopicField.getText().trim(), environment("CPWS_MQTT_USERNAME", ""),
                environment("CPWS_MQTT_PASSWORD", ""));
        } catch (IllegalArgumentException e) {
            showStatus(e.getMessage(), true);
            return;
        }

        AssistantMqttClient candidate = new AssistantMqttClient(settings, createMqttListener());
        connecting = true;
        showStatus("Connecting to MQTT broker...", false);
        updateControls();
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                candidate.connect();
                return null;
            }

            @Override
            protected void done() {
                connecting = false;
                try {
                    get();
                    mqttClient = candidate;
                    showStatus("MQTT connected.", false);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    candidate.close();
                    showStatus("MQTT connection was interrupted.", true);
                } catch (ExecutionException e) {
                    candidate.close();
                    String message = mqttConnectionError(e);
                    showStatus(message, true);
                    appendMessage("System", message);
                }
                updateControls();
            }
        }.execute();
    }

    private AssistantMqttClient.Listener createMqttListener() {
        return new AssistantMqttClient.Listener() {
            @Override
            public void connectionChanged(boolean connected, String detail) {
                SwingUtilities.invokeLater(() -> {
                    showStatus(detail, !connected);
                    updateControls();
                });
            }

            @Override
            public void event(AssistantProtocol.Event event) {
                SwingUtilities.invokeLater(() -> handleEvent(event));
            }

            @Override
            public void error(String message) {
                SwingUtilities.invokeLater(() -> {
                    appendMessage("System", message);
                    showStatus("Invalid MQTT message.", true);
                });
            }
        };
    }

    private void disconnect() {
        AssistantMqttClient client = mqttClient;
        mqttClient = null;
        connecting = true;
        updateControls();
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                client.close();
                return null;
            }

            @Override
            protected void done() {
                connecting = false;
                finishRequest("MQTT disconnected.");
                showStatus("MQTT disconnected.", false);
                updateControls();
            }
        }.execute();
    }

    private void sendMessage() {
        if (mqttClient == null || !mqttClient.isConnected() || activeRequestId != null) {
            return;
        }
        String text = messageArea.getText().trim();
        if (text.isEmpty()) {
            return;
        }
        if (text.length() > MAX_MESSAGE_CHARS) {
            showStatus("Message exceeds " + MAX_MESSAGE_CHARS + " characters.", true);
            return;
        }

        String requestId = AssistantProtocol.newId();
        AssistantMqttClient client = mqttClient;
        activeRequestId = requestId;
        agentCompleted = false;
        toolCallsInProgress = 0;
        handledToolCallIds.clear();
        appendMessage("You", text);
        messageArea.setText("");
        showStatus("Sending message...", false);
        updateControls();
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                client.publishChat(sessionId, requestId, text, switchboard.isConnected());
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                    if (requestId.equals(activeRequestId)) {
                        showStatus("Waiting for assistant...", false);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    failRequest(requestId, "Message send was interrupted.");
                } catch (ExecutionException e) {
                    failRequest(requestId, errorMessage(e));
                }
            }
        }.execute();
    }

    private void handleEvent(AssistantProtocol.Event event) {
        if (activeRequestId == null || !activeRequestId.equals(event.requestId())) {
            return;
        }
        switch (event.type()) {
            case "assistant_message" -> appendMessage("Assistant", event.text());
            case "tool_call" -> approveToolCall(event);
            case "complete" -> {
                agentCompleted = true;
                if (toolCallsInProgress == 0) {
                    finishRequest("Assistant finished.");
                }
            }
            case "error" -> {
                appendMessage("System", event.text());
                finishRequest("Assistant returned an error.");
            }
            default -> showStatus("Unsupported assistant event.", true);
        }
    }

    private void approveToolCall(AssistantProtocol.Event call) {
        if (call.toolCallId() == null || handledToolCallIds.contains(call.toolCallId())) {
            return;
        }
        if (handledToolCallIds.size() >= MAX_TOOL_CALLS_PER_REQUEST) {
            reportToolResult(call, "invalid", "This request exceeded the tool-call limit.");
            return;
        }
        handledToolCallIds.add(call.toolCallId());

        String summary;
        try {
            summary = toolExecutor.approvalSummary(call);
        } catch (Exception e) {
            reportToolResult(call, "invalid", messageOf(e));
            return;
        }

        JTextArea details = new JTextArea(summary, 10, 44);
        details.setEditable(false);
        details.setLineWrap(true);
        details.setWrapStyleWord(true);
        details.setBackground(GuiSupport.PANEL);
        details.setForeground(GuiSupport.TEXT);
        details.setBorder(new EmptyBorder(8, 8, 8, 8));
        JPanel approvalPanel = new JPanel(new BorderLayout(0, 7));
        JLabel heading = new JLabel("The assistant requested: " + call.toolName());
        heading.setForeground(GuiSupport.TEXT);
        approvalPanel.add(heading, BorderLayout.NORTH);
        JScrollPane detailsScrollPane = new JScrollPane(details);
        detailsScrollPane.setPreferredSize(new Dimension(430, 210));
        approvalPanel.add(detailsScrollPane, BorderLayout.CENTER);

        int choice = JOptionPane.showConfirmDialog(this, approvalPanel,
            "Approve assistant action", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (!call.requestId().equals(activeRequestId)) {
            appendMessage("System", "Ignored a stale assistant action.");
            return;
        }
        if (choice != JOptionPane.YES_OPTION) {
            reportToolResult(call, "denied", "The user declined this action.");
            return;
        }
        executeApprovedTool(call);
    }

    private void executeApprovedTool(AssistantProtocol.Event call) {
        if (!call.requestId().equals(activeRequestId)) {
            return;
        }
        AssistantMqttClient client = mqttClient;
        if (client == null || !client.isConnected()) {
            reportToolResult(call, "error", "MQTT connection is unavailable.");
            return;
        }
        toolCallsInProgress++;
        showStatus("Executing approved action...", false);
        updateControls();
        String filePassword = call.toolName().equals("upload_file") || call.toolName().equals("download_file")
            ? filesPanel.filePasswordForApprovedAction() : null;
        String connectionToken = null;
        if (call.toolName().equals("connect_server")) {
            connectionToken = serverPanel.assistantTokenForTarget(call.arguments().get("host").asText(),
                call.arguments().get("port").intValue(), call.arguments().get("https").booleanValue());
        }
        String approvedConnectionToken = connectionToken;
        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() throws Exception {
                return toolExecutor.execute(call, filePassword, approvedConnectionToken);
            }

            @Override
            protected void done() {
                String result;
                String resultStatus;
                try {
                    result = get();
                    resultStatus = "ok";
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    result = "Action was interrupted.";
                    resultStatus = "error";
                } catch (ExecutionException e) {
                    result = errorMessage(e);
                    resultStatus = "error";
                }
                publishToolResult(client, call, resultStatus, result);
                appendMessage("Action " + call.toolName(), resultStatus.equals("ok") ? result : "Failed: " + result);
                completeToolCall();
            }
        }.execute();
    }

    private void reportToolResult(AssistantProtocol.Event call, String status, String result) {
        AssistantMqttClient client = mqttClient;
        if (client == null) {
            appendMessage("System", "Could not report assistant action: MQTT is disconnected.");
            return;
        }
        toolCallsInProgress++;
        publishToolResult(client, call, status, result);
    }

    private void publishToolResult(AssistantMqttClient client, AssistantProtocol.Event call,
                                   String status, String result) {
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                client.publishToolResult(call.requestId(), call.toolCallId(), call.toolName(), status, result);
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    appendMessage("System", "Unable to return tool result to the assistant.");
                } catch (ExecutionException e) {
                    appendMessage("System", "Unable to return tool result: " + errorMessage(e));
                }
                completeToolCall();
            }
        }.execute();
    }

    private void completeToolCall() {
        toolCallsInProgress = Math.max(0, toolCallsInProgress - 1);
        if (agentCompleted && toolCallsInProgress == 0) {
            finishRequest("Assistant finished.");
        } else {
            showStatus("Waiting for assistant...", false);
            updateControls();
        }
    }

    private void failRequest(String requestId, String message) {
        if (requestId.equals(activeRequestId)) {
            appendMessage("System", message);
            finishRequest("Request failed.");
        }
    }

    private void finishRequest(String status) {
        activeRequestId = null;
        agentCompleted = false;
        toolCallsInProgress = 0;
        handledToolCallIds.clear();
        showStatus(status, status.contains("failed") || status.contains("error"));
        updateControls();
    }

    private void appendMessage(String speaker, String message) {
        if (!conversationArea.getText().isEmpty()) {
            conversationArea.append("\n\n");
        }
        conversationArea.append(speaker + ":\n" + message);
        conversationArea.setCaretPosition(conversationArea.getDocument().getLength());
    }

    private void updateControls() {
        boolean connected = mqttClient != null && mqttClient.isConnected();
        boolean available = connected && !connecting;
        connectionButton.setText(mqttClient == null ? "Connect" : "Disconnect");
        connectionButton.setEnabled(!connecting);
        sendButton.setEnabled(available && activeRequestId == null);
        messageArea.setEnabled(!connecting && activeRequestId == null);
        brokerUriField.setEnabled(mqttClient == null && !connecting);
        requestTopicField.setEnabled(mqttClient == null && !connecting);
        responseTopicField.setEnabled(mqttClient == null && !connecting);
        resultTopicField.setEnabled(mqttClient == null && !connecting);
    }

    private void showStatus(String message, boolean error) {
        statusLabel.setText(message);
        statusLabel.setForeground(error ? GuiSupport.ERROR : GuiSupport.MUTED);
    }

    private static String errorMessage(ExecutionException exception) {
        return messageOf(exception.getCause());
    }

    private static String mqttConnectionError(ExecutionException exception) {
        Throwable cause = exception.getCause();
        if (cause instanceof MqttException mqttException) {
            Throwable detail = mqttException.getCause();
            String reason = detail != null && detail.getMessage() != null
                ? detail.getMessage() : mqttException.getMessage();
            return "Cannot reach the MQTT broker/agent bridge. Check the broker URI and confirm both services are running."
                + (reason == null ? "" : " Details: " + reason);
        }
        return errorMessage(exception);
    }

    private static String messageOf(Throwable cause) {
        return cause == null || cause.getMessage() == null
            ? "Assistant operation failed." : cause.getMessage();
    }

    private static String environment(String key, String fallback) {
        String value = System.getenv(key);
        return value == null || value.isBlank() ? fallback : value;
    }
}