package org.example;

/**
 * Simple implementation of `FileRequestHandler` which logs requests.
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
