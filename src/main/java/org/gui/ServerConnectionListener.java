package org.gui;

/**
 * Receives connection-state changes from the shared switchboard.
 *
 * @author Marshall Ramsey
 * @version 1.0.0
 */
@FunctionalInterface
public interface ServerConnectionListener {
    void connectionChanged(boolean connected, String server);
}
