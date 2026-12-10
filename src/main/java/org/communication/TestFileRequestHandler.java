package org.communication;

/**
 * Simple implementation of `FileRequestHandler` which logs requests.
 *
 * @author Evan Overman
 * @version 1.0.0
 */
public class TestFileRequestHandler implements FileRequestHandler {
    public byte[] handleDownloadRequest(String path) {
        System.out.println("[TestFileRequestHandler] Got download request for: " + path);
        return new byte[]{};
    }

    public void handleUploadRequest(String path, byte[] contents) {
        System.out.println("[TestFileRequestHandler] Got upload request (" + contents.length + " bytes) for: " + path);
    }
}
