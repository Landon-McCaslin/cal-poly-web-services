package org.gui;

import org.communication.LambdaResult;
import org.communication.SnippetValidator;

import javax.swing.AbstractAction;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.net.ConnectException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutionException;

/**
 * Provides a JavaScript editor and displays remote Lambda execution results.
 *
 * @author Marshall Ramse
 * @version 1.0.0
 */
public final class LambdaPanel extends JPanel implements ServerConnectionListener {
    private final Switchboard switchboard;
    private final JTextArea sourceArea = new JTextArea();
    private final JTextArea outputArea = new JTextArea();
    private final JLabel sourceSizeLabel = new JLabel("0 / 65536 bytes");
    private final JLabel executionStatusLabel = new JLabel("Connect to a server to run JavaScript.");
    private final JButton runButton = new JButton("Run");
    private final JButton clearOutputButton = new JButton("Clear output");
    private boolean executionInProgress;
    private long taskGeneration;

    public LambdaPanel(Switchboard switchboard) {
        this.switchboard = switchboard;
        buildView();
        switchboard.addConnectionListener(this);
    }

    private void buildView() {
        JPanel page = GuiSupport.createPage("Lambda editor", "Write JavaScript and view execution output.");
        configureCodeArea(sourceArea, true);
        configureCodeArea(outputArea, false);

        JLabel sourceTitle = new JLabel("JavaScript source");
        sourceTitle.setForeground(GuiSupport.TEXT);
        sourceSizeLabel.setForeground(GuiSupport.MUTED);
        runButton.setBackground(GuiSupport.SUCCESS);
        runButton.setForeground(GuiSupport.BACKGROUND);
        runButton.setFocusPainted(false);
        runButton.setBorder(new EmptyBorder(8, 14, 8, 14));
        clearOutputButton.setBackground(GuiSupport.PANEL);
        clearOutputButton.setForeground(GuiSupport.TEXT);
        clearOutputButton.setFocusPainted(false);
        clearOutputButton.setBorder(new EmptyBorder(8, 12, 8, 12));

        JPanel sourceActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        sourceActions.setOpaque(false);
        sourceActions.add(sourceSizeLabel);
        sourceActions.add(runButton);
        JPanel sourceHeader = new JPanel(new BorderLayout());
        sourceHeader.setOpaque(false);
        sourceHeader.add(sourceTitle, BorderLayout.WEST);
        sourceHeader.add(sourceActions, BorderLayout.EAST);

        JScrollPane sourceScrollPane = new JScrollPane(sourceArea);
        sourceScrollPane.setBorder(javax.swing.BorderFactory.createLineBorder(GuiSupport.BORDER));
        sourceScrollPane.getViewport().setBackground(GuiSupport.PANEL);
        JPanel sourcePanel = new JPanel(new BorderLayout(0, 8));
        sourcePanel.setOpaque(false);
        sourcePanel.add(sourceHeader, BorderLayout.NORTH);
        sourcePanel.add(sourceScrollPane, BorderLayout.CENTER);

        JLabel outputTitle = new JLabel("Console output");
        outputTitle.setForeground(GuiSupport.TEXT);
        executionStatusLabel.setForeground(GuiSupport.MUTED);
        JPanel outputActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        outputActions.setOpaque(false);
        outputActions.add(executionStatusLabel);
        outputActions.add(clearOutputButton);
        JPanel outputHeader = new JPanel(new BorderLayout());
        outputHeader.setOpaque(false);
        outputHeader.add(outputTitle, BorderLayout.WEST);
        outputHeader.add(outputActions, BorderLayout.EAST);

        JScrollPane outputScrollPane = new JScrollPane(outputArea);
        outputScrollPane.setBorder(javax.swing.BorderFactory.createLineBorder(GuiSupport.BORDER));
        outputScrollPane.getViewport().setBackground(GuiSupport.PANEL);
        JPanel outputPanel = new JPanel(new BorderLayout(0, 8));
        outputPanel.setOpaque(false);
        outputPanel.add(outputHeader, BorderLayout.NORTH);
        outputPanel.add(outputScrollPane, BorderLayout.CENTER);

        JSplitPane editorConsole = new JSplitPane(JSplitPane.VERTICAL_SPLIT, sourcePanel, outputPanel);
        editorConsole.setResizeWeight(0.65);
        editorConsole.setContinuousLayout(true);
        editorConsole.setBorder(null);
        editorConsole.setDividerSize(8);
        editorConsole.setDividerLocation(0.65);

        runButton.addActionListener(event -> execute());
        clearOutputButton.addActionListener(event -> clearOutput());
        sourceArea.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                updateSourceSize();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                updateSourceSize();
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                updateSourceSize();
            }
        });
        sourceArea.getInputMap(JComponent.WHEN_FOCUSED).put(
            KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.CTRL_DOWN_MASK), "run-lambda");
        sourceArea.getActionMap().put("run-lambda", new AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent event) {
                execute();
            }
        });

        GuiSupport.addPageContent(page, editorConsole);
        setLayout(new BorderLayout());
        setOpaque(false);
        add(page, BorderLayout.CENTER);
        updateSourceSize();
        updateControls();
    }

    private void configureCodeArea(JTextArea area, boolean editable) {
        area.setEditable(editable);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        area.setBackground(GuiSupport.PANEL);
        area.setForeground(GuiSupport.TEXT);
        area.setCaretColor(GuiSupport.TEXT);
        area.setTabSize(2);
        area.setLineWrap(false);
        area.setBorder(new EmptyBorder(10, 10, 10, 10));
    }

    private void updateSourceSize() {
        int sourceBytes = sourceArea.getText().getBytes(StandardCharsets.UTF_8).length;
        sourceSizeLabel.setText(sourceBytes + " / " + SnippetValidator.MAX_SOURCE_BYTES + " bytes");
        sourceSizeLabel.setForeground(sourceBytes > SnippetValidator.MAX_SOURCE_BYTES
            ? GuiSupport.ERROR : GuiSupport.MUTED);
        updateControls();
    }

    private void updateControls() {
        boolean validSource = SnippetValidator.validate(sourceArea.getText()) == null;
        runButton.setEnabled(switchboard.isConnected() && !executionInProgress && validSource);
    }

    private void execute() {
        String source = sourceArea.getText();
        String validationError = SnippetValidator.validate(source);
        if (validationError != null) {
            showStatus(validationError, true);
            return;
        }
        if (!switchboard.isConnected()) {
            showStatus("Not connected to a server.", true);
            return;
        }

        executionInProgress = true;
        long requestGeneration = ++taskGeneration;
        updateControls();
        showStatus("Running...", false);
        new SwingWorker<LambdaResult, Void>() {
            @Override
            protected LambdaResult doInBackground() throws Exception {
                return switchboard.runRemoteLambda(source);
            }

            @Override
            protected void done() {
                if (requestGeneration != taskGeneration) {
                    return;
                }
                executionInProgress = false;
                try {
                    LambdaResult result = get();
                    String output = result.getOutput();
                    if (output == null || output.isEmpty()) {
                        output = result.getReturnCode() == 0 ? "Execution succeeded." : "No output returned.";
                    }
                    outputArea.setText(output);
                    outputArea.setCaretPosition(outputArea.getDocument().getLength());
                    boolean succeeded = result.getReturnCode() == 0;
                    showStatus((succeeded ? "Succeeded" : "Failed")
                        + " (return code " + result.getReturnCode() + ")", !succeeded);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    outputArea.setText("Execution was interrupted.");
                    showStatus("Execution was interrupted.", true);
                } catch (ExecutionException e) {
                    String message = failureMessage(e.getCause());
                    outputArea.setText(message);
                    showStatus("Request failed. See details in output.", true);
                }
                updateControls();
            }
        }.execute();
    }

    private void clearOutput() {
        outputArea.setText("");
        showStatus("Output cleared.", false);
    }

    private void showStatus(String message, boolean error) {
        executionStatusLabel.setText(message);
        executionStatusLabel.setForeground(error ? GuiSupport.ERROR : GuiSupport.MUTED);
    }

    static String failureMessage(Throwable cause) {
        for (Throwable current = cause; current != null; current = current.getCause()) {
            if (current instanceof ConnectException || current instanceof UnknownHostException
                    || current instanceof java.net.http.HttpConnectTimeoutException) {
                return "Cannot reach the CPWS server. Start it with `java -jar target/cpws-1.0-SNAPSHOT.jar server` "
                    + "and check the Server tab host, port, and HTTPS settings. " + detail(current);
            }
        }
        if (cause instanceof IOException && cause.getMessage() != null
                && cause.getMessage().contains("Invalid lambda response")) {
            return "The configured server did not return a CPWS Lambda response. Check that the host and port "
                + "point to the running CPWS server. " + cause.getMessage();
        }
        return cause == null ? "Lambda request failed for an unknown reason."
            : cause.getClass().getSimpleName() + ": " + detail(cause);
    }

    private static String detail(Throwable cause) {
        return cause == null || cause.getMessage() == null ? "" : cause.getMessage();
    }

    @Override
    public void connectionChanged(boolean connected, String server) {
        Runnable update = () -> {
            taskGeneration++;
            executionInProgress = false;
            showStatus(connected ? "Ready to run." : "Connect to a server to run JavaScript.", false);
            updateControls();
        };
        if (SwingUtilities.isEventDispatchThread()) {
            update.run();
        } else {
            SwingUtilities.invokeLater(update);
        }
    }
}