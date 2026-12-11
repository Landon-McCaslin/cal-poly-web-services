package org.example;

import java.nio.charset.StandardCharsets;

/** Validation for JavaScript files submitted for immediate execution. */
public final class SnippetValidator {
    public static final int INVALID_SNIPPET = 4;
    public static final int MAX_SOURCE_BYTES = 64 * 1024;
    public static final String SIZE_ERROR = "JavaScript source must not exceed " + MAX_SOURCE_BYTES + " bytes.";

    private SnippetValidator() {
    }

    /** Returns an error message, or null when the snippet is valid. */
    public static String validate(String filename, String source) {
        if (filename == null || filename.isBlank() || !filename.endsWith(".js")) {
            return "Only .js JavaScript files are supported.";
        }
        if (source == null || source.isBlank()) {
            return "JavaScript source must not be empty.";
        }
        if (source.length() > MAX_SOURCE_BYTES
                || source.getBytes(StandardCharsets.UTF_8).length > MAX_SOURCE_BYTES) {
            return SIZE_ERROR;
        }
        return null;
    }
}
