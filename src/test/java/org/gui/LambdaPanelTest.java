package org.gui;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.ConnectException;

import static org.junit.jupiter.api.Assertions.assertTrue;

class LambdaPanelTest {
    @Test
    void unreachableServerMessageIncludesHowToStartServer() {
        IOException failure = new IOException("connection failed", new ConnectException("Connection refused"));

        String message = LambdaPanel.failureMessage(failure);

        assertTrue(message.contains("Cannot reach the CPWS server"));
        assertTrue(message.contains("target/cpws-1.0-SNAPSHOT.jar server"));
        assertTrue(message.contains("Connection refused"));
    }

    @Test
    void invalidLambdaResponseSuggestsCheckingServerTarget() {
        IOException failure = new IOException("Invalid lambda response (HTTP 404)");

        String message = LambdaPanel.failureMessage(failure);

        assertTrue(message.contains("did not return a CPWS Lambda response"));
        assertTrue(message.contains("HTTP 404"));
    }

    @Test
    void otherFailuresRetainTheirExceptionTypeAndMessage() {
        String message = LambdaPanel.failureMessage(new IOException("server unavailable"));

        assertTrue(message.contains("IOException"));
        assertTrue(message.contains("server unavailable"));
    }
}