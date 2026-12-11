package org.example;

/**
 * Handler for client requests to the server for access to file storage
 *
 * @author Evan Overman
 * @version 1.0.0
 */
public interface FileRequestHandler {
    /**
     * Given the path to a file requested for downloading, return the message to
     * be sent back. If a file is missing return an empty array.
     */
    byte[] handleDownloadRequest(String path);

    /**
     * Given a path a file contents save the uploaded file.
     */
    void handleUploadRequest(String path, byte[] contents);
}
