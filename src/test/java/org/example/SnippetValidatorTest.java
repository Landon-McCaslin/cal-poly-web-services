package org.example;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class SnippetValidatorTest {
    @Test
    void acceptsJavaScriptAtTheSizeLimit() {
        String source = "1;" + " ".repeat(SnippetValidator.MAX_SOURCE_BYTES - 2);

        assertNull(SnippetValidator.validate("hello.js", source));
    }

    @Test
    void rejectsUnsupportedOrMissingFilenames() {
        for (String filename : new String[] {null, "", "hello.py", "hello.js.txt"}) {
            assertEquals("Only .js JavaScript files are supported.",
                    SnippetValidator.validate(filename, "print('hello');"));
        }
    }

    @Test
    void rejectsMissingAndBlankSource() {
        for (String source : new String[] {null, "", " \n\t"}) {
            assertNotNull(SnippetValidator.validate("hello.js", source));
        }
    }

    @Test
    void measuresTheLimitInUtf8Bytes() {
        String source = "// " + "\u00e9".repeat(SnippetValidator.MAX_SOURCE_BYTES / 2);

        assertEquals(SnippetValidator.SIZE_ERROR, SnippetValidator.validate("hello.js", source));
        assertEquals(SnippetValidator.SIZE_ERROR,
                SnippetValidator.validate("hello.js", "x".repeat(SnippetValidator.MAX_SOURCE_BYTES + 1)));
    }
}
