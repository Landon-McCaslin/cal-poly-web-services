package org.communication;

import java.nio.charset.StandardCharsets;

/** Validation for JavaScript source submitted for immediate execution.
 * 
 * @author Anay Nagar
 * @version 1.0.0
 */
public final class SnippetValidator {
    public static final int INVALID_SNIPPET = 4;
    public static final int MAX_SOURCE_BYTES = 64 * 1024;
    public static final String SIZE_ERROR = "JavaScript source must not exceed " + MAX_SOURCE_BYTES + " bytes.";

    private SnippetValidator() {
    }

    /** Returns an error message, or null when the snippet is valid. */
    public static String validate(String source) {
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
