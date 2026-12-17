package org.communication;

import org.storage.FileRequestContext;
import org.storage.FileTransferException;

import java.io.IOException;

/**
 * Handler for client requests to the server for access to file storage
 *
 * Updated by Landon McCaslin to pass request identity and optional file passwords to storage handlers.
 *
 * @author Evan Overman
 * @version 2.1.0
 */
public interface FileRequestHandler {
    /**
     * Read a relative storage path. Empty files return an empty array; failures
     * throw IOException (or FileTransferException for a specific HTTP status).
     */
    byte[] handleDownloadRequest(String path) throws IOException;

    /**
     * Save the contents at a relative storage path.
     */
    void handleUploadRequest(String path, byte[] contents) throws IOException;

    default byte[] handleDownloadRequest(String path, FileRequestContext context) throws IOException {
        return handleDownloadRequest(path);
    }

    default void handleUploadRequest(String path, byte[] contents, FileRequestContext context) throws IOException {
        handleUploadRequest(path, contents);
    }

    /** The caller owns the password buffer and clears it after the request. */
    default byte[] handleDownloadRequest(String path, FileRequestContext context, char[] password) throws IOException {
        if (password != null) {
            throw new FileTransferException(501, "File encryption is unavailable.");
        }
        return handleDownloadRequest(path, context);
    }

    default void handleUploadRequest(String path, byte[] contents, FileRequestContext context, char[] password)
            throws IOException {
        if (password != null) {
            throw new FileTransferException(501, "File encryption is unavailable.");
        }
        handleUploadRequest(path, contents, context);
    }
}
