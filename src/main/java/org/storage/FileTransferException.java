package org.storage;

import java.io.IOException;

/** A file-transfer failure with an HTTP status and a safe client-facing message. */
public class FileTransferException extends IOException {
    private final int statusCode;

    public FileTransferException(int statusCode, String message) {
        super(message);
        this.statusCode = statusCode;
    }

    public int statusCode() {
        return statusCode;
    }
}
