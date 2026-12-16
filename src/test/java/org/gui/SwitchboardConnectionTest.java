package org.gui;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SwitchboardConnectionTest {

    @Test
    void listenerReceivesInitialAndDisconnectState() {
        Switchboard switchboard = new Switchboard();
        AtomicBoolean connected = new AtomicBoolean(true);
        AtomicReference<String> server = new AtomicReference<>("unexpected");

        switchboard.addConnectionListener((isConnected, address) -> {
            connected.set(isConnected);
            server.set(address);
        });

        assertFalse(connected.get());
        assertEquals("", server.get());

        switchboard.serverDisconnect("127.0.0.1");

        assertFalse(connected.get());
        assertEquals("", server.get());
    }

    @Test
    void listenerReceivesConnectedState() {
        Switchboard switchboard = new Switchboard();
        AtomicBoolean connected = new AtomicBoolean(false);
        AtomicReference<String> server = new AtomicReference<>("");

        switchboard.addConnectionListener((isConnected, address) -> {
            connected.set(isConnected);
            server.set(address);
        });

        switchboard.serverConnect("127.0.0.1");

        assertTrue(connected.get());
        assertTrue(server.get().startsWith("127.0.0.1:"));

        switchboard.serverDisconnect("127.0.0.1");
    }

    @Test
    void explicitSettingsUpdateStatusWithoutExposingBearerToken() {
        Switchboard switchboard = new Switchboard();
        AtomicBoolean connected = new AtomicBoolean(false);
        AtomicReference<String> server = new AtomicReference<>("");
        switchboard.addConnectionListener((isConnected, address) -> {
            connected.set(isConnected);
            server.set(address);
        });

        String result = switchboard.serverConnect("server.example", 8443, true, "secret-token");

        assertEquals("Connected to server.example:8443 (HTTPS)", result);
        assertTrue(connected.get());
        assertEquals("server.example:8443 (HTTPS)", server.get());
        String information = switchboard.serverDisplayInfo();
        assertTrue(information.contains("bearer token set"));
        assertTrue(information.contains("HTTPS enabled"));
        assertFalse(information.contains("secret-token"));

        switchboard.serverDisconnect("");
        assertFalse(connected.get());
    }
}
