package org.communication;

/**
 * Simple implementation of {@link FileRequestHandler} that logs requests.
 *
 * Updated by Landon McCaslin to move the handler into the communication package.
 *
 * @author Evan Overman
 * @version 1.0.1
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
