package org.gui;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.JTextField;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.ExecutionException;

/**
 * Provides remote file upload and download controls for the active server session.
 *
 * Updated by Landon McCaslin to clarify the upload confirmation when the remote path already exists.
 *
 * @author Marshall Ramsey
 * @version 1.0.1
 */
public final class FileWorkspacePanel extends JPanel implements ServerConnectionListener {
    private final Switchboard switchboard;
    private final TransferHistory transferHistory;
    private final JTextField remotePathField = new JTextField(34);
    private final JLabel statusLabel = new JLabel("Connect to a server to browse files.");
    private final JButton uploadButton = new JButton("Upload");
    private final JButton downloadButton = new JButton("Download");
    private final JPasswordField filePasswordField = new JPasswordField(
        environment("CPWS_FILE_PASSWORD", ""), 14);
    private final JList<String> recentTransfersList;
    private boolean operationInProgress;
    private long taskGeneration;

    public FileWorkspacePanel(Switchboard switchboard, TransferHistory transferHistory) {
        this.switchboard = switchboard;
        this.transferHistory = transferHistory;
        recentTransfersList = new JList<>(transferHistory.model());
        buildView();
        switchboard.addConnectionListener(this);
    }

    private void buildView() {
        JPanel page = GuiSupport.createPage("File workspace",
            "Upload and download files on the connected server.");
        JPanel workspace = new JPanel(new BorderLayout(0, 10));
        workspace.setOpaque(false);

        JLabel remotePathLabel = new JLabel("Remote path");
        remotePathLabel.setForeground(GuiSupport.MUTED);
        GuiSupport.styleInput(remotePathField);
        JPanel pathRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        pathRow.setOpaque(false);
        pathRow.add(remotePathLabel);
        pathRow.add(remotePathField);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.add(uploadButton);
        actions.add(downloadButton);

        JLabel passwordLabel = new JLabel("File password");
        passwordLabel.setForeground(GuiSupport.MUTED);
        GuiSupport.styleInput(filePasswordField);
        JPanel transferOptions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        transferOptions.setOpaque(false);
        transferOptions.add(passwordLabel);
        transferOptions.add(filePasswordField);

        JPanel controls = new JPanel(new BorderLayout(0, 10));
        controls.setOpaque(false);
        controls.add(pathRow, BorderLayout.NORTH);
        controls.add(actions, BorderLayout.CENTER);
        controls.add(transferOptions, BorderLayout.SOUTH);
        workspace.add(controls, BorderLayout.NORTH);

        statusLabel.setForeground(GuiSupport.MUTED);
        recentTransfersList.setBackground(GuiSupport.PANEL);
        recentTransfersList.setForeground(GuiSupport.TEXT);
        recentTransfersList.setSelectionBackground(new java.awt.Color(63, 63, 70));
        recentTransfersList.setSelectionForeground(GuiSupport.TEXT);
        JScrollPane historyScrollPane = new JScrollPane(recentTransfersList);
        historyScrollPane.setPreferredSize(new Dimension(1, 120));
        historyScrollPane.setBorder(BorderFactory.createLineBorder(GuiSupport.BORDER));
        historyScrollPane.getViewport().setBackground(GuiSupport.PANEL);

        JPanel activity = new JPanel(new BorderLayout(0, 5));
        activity.setOpaque(false);
        JLabel activityTitle = new JLabel("Recent transfers");
        activityTitle.setForeground(GuiSupport.TEXT);
        activity.add(activityTitle, BorderLayout.NORTH);
        activity.add(historyScrollPane, BorderLayout.CENTER);
        activity.add(statusLabel, BorderLayout.SOUTH);
        workspace.add(activity, BorderLayout.SOUTH);

        uploadButton.addActionListener(event -> chooseUploadFile());
        downloadButton.addActionListener(event -> chooseDownloadLocation());
        remotePathField.addActionListener(event -> chooseDownloadLocation());

        GuiSupport.addPageContent(page, workspace);
        setLayout(new BorderLayout());
        setOpaque(false);
        add(page, BorderLayout.CENTER);
        updateControls();
    }

    private void chooseUploadFile() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Choose a file to upload");
        chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }

        Path localPath = chooser.getSelectedFile().toPath();
        String remotePath = remotePathField.getText().trim();
        if (remotePath.isEmpty()) {
            remotePath = localPath.getFileName().toString();
            remotePathField.setText(remotePath);
        }
        String confirmedPath = remotePath;
        if (JOptionPane.showConfirmDialog(this,
                "Upload to " + confirmedPath + "?\nIf a file already exists at that path, this upload will replace it.",
                "Confirm upload", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE)
                != JOptionPane.YES_OPTION) {
            return;
        }

        String password = currentFilePassword();
        runFileOperation("Uploading " + localPath.getFileName() + "...", () -> {
            switchboard.uploadRemoteFile(localPath, confirmedPath, password);
            return "Uploaded " + localPath.getFileName() + " to /" + confirmedPath;
        });
    }

    private void chooseDownloadLocation() {
        String remotePath = remotePathField.getText().trim();
        if (remotePath.isEmpty()) {
            showStatus("Enter a remote path to download.", true);
            return;
        }

        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Save remote file");
        chooser.setSelectedFile(new File(Path.of(remotePath).getFileName().toString()));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }

        Path localPath = chooser.getSelectedFile().toPath();
        if (Files.exists(localPath) && JOptionPane.showConfirmDialog(this,
                "Replace the local file " + localPath.getFileName() + "?", "Confirm replacement",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) {
            return;
        }

        String password = currentFilePassword();
        runFileOperation("Downloading " + remotePath + "...", () -> {
            switchboard.downloadRemoteFile(remotePath, localPath, password);
            return "Downloaded " + remotePath + " to " + localPath;
        });
    }

    private void runFileOperation(String progressMessage, FileTask task) {
        if (!switchboard.isConnected() || operationInProgress) {
            return;
        }
        operationInProgress = true;
        long requestGeneration = ++taskGeneration;
        updateControls();
        showStatus(progressMessage, false);
        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() throws Exception {
                return task.run();
            }

            @Override
            protected void done() {
                if (requestGeneration != taskGeneration) {
                    return;
                }
                operationInProgress = false;
                try {
                    String result = get();
                    showStatus(result, false);
                    transferHistory.record(result);
                    updateControls();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    showStatus("File transfer was interrupted.", true);
                    updateControls();
                } catch (ExecutionException e) {
                    String message = errorMessage(e);
                    showStatus(message, true);
                    transferHistory.record("Failed: " + message);
                    updateControls();
                }
            }
        }.execute();
    }

    private void updateControls() {
        boolean enabled = switchboard.isConnected() && !operationInProgress;
        remotePathField.setEnabled(enabled);
        uploadButton.setEnabled(enabled);
        downloadButton.setEnabled(enabled);
    }

    String filePasswordForApprovedAction() {
        return currentFilePassword();
    }

    private String currentFilePassword() {
        return optionalPassword(filePasswordField.getPassword());
    }

    static String optionalPassword(char[] password) {
        if (password == null || password.length == 0) {
            if (password != null) {
                Arrays.fill(password, '\0');
            }
            return null;
        }
        try {
            return new String(password);
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    private void showStatus(String message, boolean error) {
        statusLabel.setText(message);
        statusLabel.setForeground(error ? GuiSupport.ERROR : GuiSupport.MUTED);
    }

    private static String errorMessage(ExecutionException exception) {
        Throwable cause = exception.getCause();
        return cause == null || cause.getMessage() == null
            ? "File operation failed." : cause.getMessage();
    }

    @Override
    public void connectionChanged(boolean connected, String server) {
        Runnable update = () -> {
            taskGeneration++;
            operationInProgress = false;
            showStatus(connected ? "Enter a remote path to transfer a file."
                : "Connect to a server to transfer files.", false);
            updateControls();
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

    @FunctionalInterface
    private interface FileTask {
        String run() throws Exception;
    }
}
