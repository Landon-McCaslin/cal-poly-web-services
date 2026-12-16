package org.gui;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.SwingWorker;
import javax.swing.border.EmptyBorder;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.concurrent.ExecutionException;

/**
 * Displays in-session transfers and the database file-access audit log.
 *
 * @author Marshall Ramsey
 * @version 1.0.0
 */
public final class HistoryPanel extends JPanel {
    private final Switchboard switchboard;
    private final JList<String> activityList;
    private final JTextArea auditArea = new JTextArea();
    private final JLabel statusLabel = new JLabel("Audit history has not been loaded.");
    private final JButton refreshButton = new JButton("Refresh");
    private boolean loading;
    private long requestGeneration;

    public HistoryPanel(Switchboard switchboard, TransferHistory transferHistory) {
        this.switchboard = switchboard;
        activityList = new JList<>(transferHistory.model());
        buildView();
    }

    private void buildView() {
        JPanel page = GuiSupport.createPage("Activity history",
            "Review file transfers and server access activity.");

        activityList.setBackground(GuiSupport.PANEL);
        activityList.setForeground(GuiSupport.TEXT);
        activityList.setSelectionBackground(new java.awt.Color(63, 63, 70));
        activityList.setSelectionForeground(GuiSupport.TEXT);
        JScrollPane activityScrollPane = new JScrollPane(activityList);
        activityScrollPane.setBorder(BorderFactory.createLineBorder(GuiSupport.BORDER));
        activityScrollPane.getViewport().setBackground(GuiSupport.PANEL);

        JLabel activityTitle = new JLabel("Recent transfers in this session");
        activityTitle.setForeground(GuiSupport.TEXT);
        JPanel activityPanel = new JPanel(new BorderLayout(0, 7));
        activityPanel.setOpaque(false);
        activityPanel.add(activityTitle, BorderLayout.NORTH);
        activityPanel.add(activityScrollPane, BorderLayout.CENTER);

        JLabel auditTitle = new JLabel("Database access log");
        auditTitle.setForeground(GuiSupport.TEXT);
        statusLabel.setForeground(GuiSupport.MUTED);
        refreshButton.setBackground(GuiSupport.PANEL);
        refreshButton.setForeground(GuiSupport.TEXT);
        refreshButton.setFocusPainted(false);
        refreshButton.setBorder(new EmptyBorder(7, 12, 7, 12));
        JPanel auditActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        auditActions.setOpaque(false);
        auditActions.add(statusLabel);
        auditActions.add(refreshButton);
        JPanel auditHeader = new JPanel(new BorderLayout());
        auditHeader.setOpaque(false);
        auditHeader.add(auditTitle, BorderLayout.WEST);
        auditHeader.add(auditActions, BorderLayout.EAST);

        auditArea.setEditable(false);
        auditArea.setLineWrap(true);
        auditArea.setWrapStyleWord(true);
        auditArea.setFont(new java.awt.Font(java.awt.Font.MONOSPACED, java.awt.Font.PLAIN, 12));
        auditArea.setBackground(GuiSupport.PANEL);
        auditArea.setForeground(GuiSupport.TEXT);
        auditArea.setBorder(new EmptyBorder(10, 10, 10, 10));
        auditArea.setText("No database history loaded.");
        JScrollPane auditScrollPane = new JScrollPane(auditArea);
        auditScrollPane.setBorder(BorderFactory.createLineBorder(GuiSupport.BORDER));
        auditScrollPane.getViewport().setBackground(GuiSupport.PANEL);

        JPanel auditPanel = new JPanel(new BorderLayout(0, 7));
        auditPanel.setOpaque(false);
        auditPanel.add(auditHeader, BorderLayout.NORTH);
        auditPanel.add(auditScrollPane, BorderLayout.CENTER);

        JSplitPane historySplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, activityPanel, auditPanel);
        historySplit.setResizeWeight(0.3);
        historySplit.setContinuousLayout(true);
        historySplit.setBorder(null);
        historySplit.setDividerSize(8);
        historySplit.setDividerLocation(0.3);
        refreshButton.addActionListener(event -> refreshAuditLog());

        GuiSupport.addPageContent(page, historySplit);
        setLayout(new BorderLayout());
        setOpaque(false);
        add(page, BorderLayout.CENTER);
    }

    private void refreshAuditLog() {
        if (loading) {
            return;
        }
        loading = true;
        long refreshGeneration = ++requestGeneration;
        refreshButton.setEnabled(false);
        statusLabel.setText("Loading...");
        auditArea.setText("Loading database history...");

        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() {
                return switchboard.fileHistory();
            }

            @Override
            protected void done() {
                if (refreshGeneration != requestGeneration) {
                    return;
                }
                loading = false;
                refreshButton.setEnabled(true);
                try {
                    String history = get();
                    auditArea.setText(history);
                    auditArea.setCaretPosition(0);
                    boolean unavailable = history.startsWith("Unable to")
                        || history.startsWith("File history is unavailable");
                    statusLabel.setText(unavailable ? "Unavailable" : "Updated just now");
                    statusLabel.setForeground(unavailable ? GuiSupport.ERROR : GuiSupport.MUTED);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    auditArea.setText("Database history refresh was interrupted.");
                    statusLabel.setText("Refresh interrupted");
                    statusLabel.setForeground(GuiSupport.ERROR);
                } catch (ExecutionException e) {
                    Throwable cause = e.getCause();
                    String message = cause == null || cause.getMessage() == null
                        ? "Unable to read database history." : cause.getMessage();
                    auditArea.setText(message);
                    statusLabel.setText("Refresh failed");
                    statusLabel.setForeground(GuiSupport.ERROR);
                }
            }
        }.execute();
    }
}