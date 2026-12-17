package org.gui;

import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests assistant tool approval summaries and execution behavior.
 *
 * Updated by Landon McCaslin to verify the preview describes when the configured bearer token is used.
 *
 * @author Marshall Ramsey
 * @version 1.0.1
 */
class AssistantToolExecutorTest {
    @Test
    void connectionPreviewValidatesTargetWithoutExposingCredentials() throws Exception {
        Switchboard switchboard = new Switchboard();
        AssistantToolExecutor executor = executor(switchboard);
        AssistantProtocol.Event call = AssistantProtocol.parseEvent("""
            {"type":"tool_call","request_id":"r-1","tool_call_id":"t-1",
             "name":"connect_server","arguments":{"host":"example.test","port":8443,"https":true}}
            """);

        String preview = executor.approvalSummary(call);

        assertTrue(preview.contains("https://example.test:8443"));
        assertTrue(preview.contains("bearer token is used only if the destination exactly matches the Server tab settings"));
    }

    @Test
    void invalidConnectionTargetsAreRejectedBeforeApproval() throws Exception {
        AssistantToolExecutor executor = executor(new Switchboard());
        AssistantProtocol.Event call = AssistantProtocol.parseEvent("""
            {"type":"tool_call","request_id":"r-1","tool_call_id":"t-1",
             "name":"connect_server","arguments":{"host":"example.test/path","port":8080,"https":false}}
            """);

        assertThrows(IOException.class, () -> executor.approvalSummary(call));
    }

    @Test
    void lambdaCannotBeProposedWithoutAnActiveServerConnection() throws Exception {
        AssistantToolExecutor executor = executor(new Switchboard());
        AssistantProtocol.Event call = AssistantProtocol.parseEvent("""
            {"type":"tool_call","request_id":"r-1","tool_call_id":"t-1",
             "name":"run_lambda","arguments":{"source":"1 + 1"}}
            """);

        assertThrows(IOException.class, () -> executor.approvalSummary(call));
    }

    @Test
    void factoryRejectsUnregisteredAssistantTools() {
        AssistantToolFactory factory = new AssistantToolFactory(new Switchboard(), new TransferHistory());

        assertThrows(IOException.class, () -> factory.create("run_shell_command"));
    }

    private static AssistantToolExecutor executor(Switchboard switchboard) {
        return new AssistantToolExecutor(switchboard, new TransferHistory());
    }
}
