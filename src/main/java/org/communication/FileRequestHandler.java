package org.communication;

import org.storage.FileRequestContext;

import java.io.IOException;

/**
 * Handler for client requests to the server for access to file storage
 *
 * @author Evan Overman
 * @version 1.0.0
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
}
