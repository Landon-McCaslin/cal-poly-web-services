package org.gui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class FileWorkspacePanelTest {
    @Test
    void blankPasswordIsOmittedFromFileRequests() {
        char[] password = new char[0];

        assertNull(FileWorkspacePanel.optionalPassword(password));
        assertArrayEquals(new char[0], password);
    }

    @Test
    void configuredPasswordIsReturnedAndTemporaryCharsAreCleared() {
        char[] password = "file-secret".toCharArray();

        assertEquals("file-secret", FileWorkspacePanel.optionalPassword(password));
        assertArrayEquals(new char[password.length], password);
    }
}