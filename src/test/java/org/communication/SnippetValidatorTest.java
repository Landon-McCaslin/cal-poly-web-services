package org.communication;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/**
 * SnippetValidatorTest
 *
 * @author Anay Nagar
 * @version 1.0.0
 */
class SnippetValidatorTest {
    @Test
    void acceptsJavaScriptAtTheSizeLimit() {
        String source = "1;" + " ".repeat(SnippetValidator.MAX_SOURCE_BYTES - 2);

        assertNull(SnippetValidator.validate(source));
    }

    @Test
    void rejectsMissingAndBlankSource() {
        for (String source : new String[] {null, "", " \n\t"}) {
            assertNotNull(SnippetValidator.validate(source));
        }
    }

    @Test
    void measuresTheLimitInUtf8Bytes() {
        String source = "// " + "\u00e9".repeat(SnippetValidator.MAX_SOURCE_BYTES / 2);

        assertEquals(SnippetValidator.SIZE_ERROR, SnippetValidator.validate(source));
        assertEquals(SnippetValidator.SIZE_ERROR,
                SnippetValidator.validate("x".repeat(SnippetValidator.MAX_SOURCE_BYTES + 1)));
    }
}
