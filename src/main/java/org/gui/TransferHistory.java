package org.gui;

import javax.swing.DefaultListModel;
import javax.swing.ListModel;
import javax.swing.SwingUtilities;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Stores a bounded, timestamped transfer history shared by GUI panels.
 *
 * @author Marshall Ramsey
 * @version 1.0.0
 */
final class TransferHistory {
    private static final int MAX_ENTRIES = 20;
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final DefaultListModel<String> entries = new DefaultListModel<>();

    ListModel<String> model() {
        return entries;
    }

    void record(String message) {
        Runnable update = () -> {
            entries.add(0, LocalDateTime.now().format(TIME_FORMAT) + "  " + message);
            while (entries.size() > MAX_ENTRIES) {
                entries.remove(entries.size() - 1);
            }
        };
        if (SwingUtilities.isEventDispatchThread()) {
            update.run();
        } else {
            SwingUtilities.invokeLater(update);
        }
    }
}