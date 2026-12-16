package org.gui;

import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;

/**
 * Provides server endpoint and bearer-token controls and reflects connection state.
 *
 * @author Marshall Ramsey
 * @version 1.0.0
 */
public final class ServerPanel extends JPanel implements ServerConnectionListener {
    private final Switchboard switchboard;
    private final JTextField hostField = new JTextField(environment("CPWS_HOST", "localhost"), 24);
    private final JTextField portField = new JTextField(environment("CPWS_PORT", "8080"), 7);
    private final JCheckBox httpsCheckBox = new JCheckBox("Use HTTPS",
        Boolean.parseBoolean(environment("CPWS_HTTPS", "false")));
    private final JPasswordField bearerTokenField = new JPasswordField(environment("CPWS_TOKEN", ""), 24);
    private final JLabel connectionDetailsLabel = new JLabel("Not connected.");
    private final JButton connectButton = new JButton("Connect");
    private final JButton disconnectButton = new JButton("Disconnect");

    public ServerPanel(Switchboard switchboard) {
        this.switchboard = switchboard;
        JPanel page = GuiSupport.createPage("Server connection",
            "Connect to a CPWS server and manage session credentials.");
        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);

        GuiSupport.styleInput(hostField);
        GuiSupport.styleInput(portField);
        GuiSupport.styleInput(bearerTokenField);
        httpsCheckBox.setForeground(GuiSupport.TEXT);
        httpsCheckBox.setOpaque(false);
        addField(form, "Host", hostField, 0);
        addField(form, "Port", portField, 1);
        addField(form, "Transport", httpsCheckBox, 2);
        addField(form, "Bearer token", bearerTokenField, 3);

        connectButton.setBackground(GuiSupport.SUCCESS);
        connectButton.setForeground(GuiSupport.BACKGROUND);
        connectButton.setFocusPainted(false);
        connectButton.setBorder(new EmptyBorder(9, 14, 9, 14));
        disconnectButton.setBackground(GuiSupport.PANEL);
        disconnectButton.setForeground(GuiSupport.TEXT);
        disconnectButton.setFocusPainted(false);
        disconnectButton.setBorder(new EmptyBorder(9, 14, 9, 14));
        disconnectButton.setEnabled(false);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        actions.setOpaque(false);
        actions.add(connectButton);
        actions.add(disconnectButton);
        addFullRow(form, actions, 4);

        connectionDetailsLabel.setForeground(GuiSupport.MUTED);
        addFullRow(form, connectionDetailsLabel, 5);

        connectButton.addActionListener(event -> connectToServer());
        disconnectButton.addActionListener(event -> disconnectFromServer());
        hostField.addActionListener(event -> connectToServer());
        portField.addActionListener(event -> connectToServer());
        bearerTokenField.addActionListener(event -> connectToServer());

        GuiSupport.addPageContent(page, form);
        setLayout(new BorderLayout());
        setOpaque(false);
        add(page, BorderLayout.CENTER);
        switchboard.addConnectionListener(this);
    }

    private void addField(JPanel form, String labelText, java.awt.Component field, int row) {
        JLabel label = new JLabel(labelText);
        label.setForeground(GuiSupport.MUTED);
        GridBagConstraints labelConstraints = new GridBagConstraints();
        labelConstraints.gridx = 0;
        labelConstraints.gridy = row;
        labelConstraints.anchor = GridBagConstraints.WEST;
        labelConstraints.insets = new Insets(0, 0, 12, 16);
        form.add(label, labelConstraints);

        GridBagConstraints fieldConstraints = new GridBagConstraints();
        fieldConstraints.gridx = 1;
        fieldConstraints.gridy = row;
        fieldConstraints.weightx = 1;
        fieldConstraints.fill = GridBagConstraints.HORIZONTAL;
        fieldConstraints.insets = new Insets(0, 0, 12, 0);
        form.add(field, fieldConstraints);
    }

    private void addFullRow(JPanel form, java.awt.Component component, int row) {
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.gridx = 0;
        constraints.gridy = row;
        constraints.gridwidth = 2;
        constraints.weightx = 1;
        constraints.fill = GridBagConstraints.HORIZONTAL;
        constraints.insets = new Insets(2, 0, 12, 0);
        form.add(component, constraints);
    }

    private void connectToServer() {
        int port;
        try {
            port = Integer.parseInt(portField.getText().trim());
        } catch (NumberFormatException e) {
            showConnectionMessage("Port must be a number.", false);
            return;
        }

        String result = switchboard.serverConnect(hostField.getText(), port,
            httpsCheckBox.isSelected(), new String(bearerTokenField.getPassword()));
        showConnectionMessage(result, result.startsWith("Connected to "));
    }

    String assistantTokenForTarget(String host, int port, boolean https) {
        return matchesConfiguredEndpoint(host, port, https)
            ? new String(bearerTokenField.getPassword()) : null;
    }

    private boolean matchesConfiguredEndpoint(String host, int port, boolean https) {
        try {
            return hostField.getText().trim().equalsIgnoreCase(host.trim())
                && Integer.parseInt(portField.getText().trim()) == port
                && httpsCheckBox.isSelected() == https;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private void disconnectFromServer() {
        showConnectionMessage(switchboard.serverDisconnect(""), false);
    }

    private void showConnectionMessage(String message, boolean connected) {
        connectionDetailsLabel.setText(message);
        connectionDetailsLabel.setForeground(connected ? GuiSupport.SUCCESS : GuiSupport.MUTED);
    }

    @Override
    public void connectionChanged(boolean connected, String server) {
        Runnable update = () -> {
            showConnectionMessage(connected ? "Connected to " + server : "Not connected.", connected);
            disconnectButton.setEnabled(connected);
        };
        if (SwingUtilities.isEventDispatchThread()) {
            update.run();
        } else {
            SwingUtilities.invokeLater(update);
        }
    }

    private static String environment(String key, String fallback) {
        String value = System.getenv(key);
        return value == null || value.isBlank() ? fallback : value;
    }
}