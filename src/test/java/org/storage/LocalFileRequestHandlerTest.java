package org.storage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests local file transfers, authorization, auditing, and password-protected storage.
 *
 * @author Landon McCaslin
 * @version 1.1.0
 */
class LocalFileRequestHandlerTest {
    @TempDir
    Path temporary;

    private final RecordingStore store = new RecordingStore();

    private LocalFileRequestHandler handler(boolean authorizationRequired, long limit) throws IOException {
        return new LocalFileRequestHandler(temporary.resolve("storage"), store, authorizationRequired, limit);
    }

    @Test
    void binaryFilesRoundTripUnderNestedPathsAndLogTheirSizes() throws Exception {
        LocalFileRequestHandler handler = handler(false, 1024);
        byte[] bytes = {0, 1, 2, (byte) 255, 10};
        FileRequestContext context = new FileRequestContext("a".repeat(64), "127.0.0.1");

        handler.handleUploadRequest("class notes/lecture.bin", bytes, context);

        assertArrayEquals(bytes, handler.handleDownloadRequest("class notes/lecture.bin", context));
        assertEquals(2, store.entries.size());
        assertEquals("UPLOAD", store.entries.get(0).operation);
        assertEquals("DOWNLOAD", store.entries.get(1).operation);
        for (Entry entry : store.entries) {
            assertEquals("class notes/lecture.bin", entry.path);
            assertEquals(context, entry.context);
            assertEquals(200, entry.status);
            assertEquals(bytes.length, entry.bytes);
        }
    }

    @Test
    void emptyFilesAreSuccessfulAndExistingFilesCanBeReplaced() throws Exception {
        LocalFileRequestHandler handler = handler(false, 1024);
        handler.handleUploadRequest("file", new byte[]{1, 2, 3});
        handler.handleUploadRequest("file", new byte[0]);

        assertArrayEquals(new byte[0], handler.handleDownloadRequest("file"));
        assertTrue(store.entries.stream().allMatch(entry -> entry.status == 200));
        try (var files = Files.list(temporary.resolve("storage"))) {
            assertEquals(List.of("file"), files.map(path -> path.getFileName().toString()).toList());
        }
    }

    @Test
    void missingFilesReturn404AndLogTheFailedAttempt() throws Exception {
        LocalFileRequestHandler handler = handler(false, 1024);
        assertStatus(404, () -> handler.handleDownloadRequest("missing/file"));
        assertEquals(404, store.entries.get(0).status);
        assertEquals(0, store.entries.get(0).bytes);
    }

    @Test
    void invalidPathsCannotEscapeStorageAndAreLogged() throws Exception {
        LocalFileRequestHandler handler = handler(false, 1024);
        String[] invalid = {"", "../outside", "folder/../../outside", "/outside", "./file",
                "folder//file", "folder/", "folder/./file", "folder\\file", "bad\u0000file",
                "bad\nfile", "a".repeat(513)};
        for (String path : invalid) {
            assertStatus(400, () -> handler.handleUploadRequest(path, new byte[]{1}));
            assertStatus(400, () -> handler.handleDownloadRequest(path));
        }
        assertEquals(invalid.length * 2, store.entries.size());
        assertTrue(store.entries.stream().allMatch(entry -> entry.status == 400));
        assertTrue(store.entries.stream().allMatch(entry -> entry.path.length() <= 512));
        assertFalse(Files.exists(temporary.resolve("outside")));
    }

    @Test
    void symbolicLinkFilesAndDirectoriesCannotExposeOutsideStorage() throws Exception {
        LocalFileRequestHandler handler = handler(false, 1024);
        Path outside = Files.createDirectory(temporary.resolve("outside"));
        Path secret = outside.resolve("secret");
        Files.write(secret, new byte[]{7});
        Files.createSymbolicLink(temporary.resolve("storage/link"), outside);
        Files.createSymbolicLink(temporary.resolve("storage/file-link"), secret);

        assertStatus(403, () -> handler.handleDownloadRequest("link/secret"));
        assertStatus(403, () -> handler.handleUploadRequest("link/new-file", new byte[]{8}));
        assertStatus(403, () -> handler.handleDownloadRequest("file-link"));
        assertStatus(403, () -> handler.handleUploadRequest("file-link", new byte[]{9}));
        assertArrayEquals(new byte[]{7}, Files.readAllBytes(secret));
        assertFalse(Files.exists(outside.resolve("new-file")));
    }

    @Test
    void deniedRequestsCannotReadOrWriteAndAreLogged() throws Exception {
        LocalFileRequestHandler handler = handler(true, 1024);
        store.allowed = false;

        assertStatus(403, () -> handler.handleUploadRequest("private/file", new byte[]{1}));
        assertStatus(403, () -> handler.handleDownloadRequest("private/file"));

        assertFalse(Files.exists(temporary.resolve("storage/private")));
        assertEquals(2, store.authorizationChecks);
        assertTrue(store.entries.stream().allMatch(entry -> entry.status == 403));
    }

    @Test
    void enabledAuthorizationPassesTheIdentityAndOperationToTheStore() throws Exception {
        LocalFileRequestHandler handler = handler(true, 1024);
        FileRequestContext context = new FileRequestContext("b".repeat(64), "127.0.0.2");
        handler.handleUploadRequest("allowed", new byte[]{1}, context);
        handler.handleDownloadRequest("allowed", context);
        assertEquals(List.of("allowed:UPLOAD", "allowed:DOWNLOAD"), store.authorizedRequests);
        assertEquals(context, store.lastAuthorizedContext);
    }

    @Test
    void disabledAuthorizationStillLogsButDoesNotConsultPermissions() throws Exception {
        LocalFileRequestHandler handler = handler(false, 1024);
        store.allowed = false;
        handler.handleUploadRequest("public", new byte[]{1});
        assertArrayEquals(new byte[]{1}, handler.handleDownloadRequest("public"));
        assertEquals(0, store.authorizationChecks);
        assertEquals(2, store.entries.size());
    }

    @Test
    void caseAliasesCannotReadOrOverwriteAnAuthorizedFile() throws Exception {
        LocalFileRequestHandler handler = handler(true, 1024);
        handler.handleUploadRequest("Report.txt", new byte[]{7});
        boolean aliases = Files.exists(temporary.resolve("storage/report.txt"));

        // Even a grant for report.txt must not grant access to Report.txt.
        assertStatus(aliases ? 403 : 404, () -> handler.handleDownloadRequest("report.txt"));
        if (aliases) {
            assertStatus(403, () -> handler.handleUploadRequest("report.txt", new byte[]{9}));
        } else {
            handler.handleUploadRequest("report.txt", new byte[]{9});
        }
        assertArrayEquals(new byte[]{7}, handler.handleDownloadRequest("Report.txt"));
    }

    @Test
    void caseAliasesInParentDirectoriesCannotBypassAuthorization() throws Exception {
        LocalFileRequestHandler handler = handler(true, 1024);
        handler.handleUploadRequest("Private/file", new byte[]{7});
        boolean aliases = Files.exists(temporary.resolve("storage/private"));

        assertStatus(aliases ? 403 : 404, () -> handler.handleDownloadRequest("private/file"));
        if (aliases) {
            assertStatus(403, () -> handler.handleUploadRequest("private/file", new byte[]{9}));
        } else {
            handler.handleUploadRequest("private/file", new byte[]{9});
        }
        assertArrayEquals(new byte[]{7}, handler.handleDownloadRequest("Private/file"));
    }

    @Test
    void authorizedUnicodePathsHaveOneCanonicalPermissionKey() throws Exception {
        LocalFileRequestHandler handler = handler(true, 1024);
        handler.handleUploadRequest("caf\u00e9/file", new byte[]{7});

        assertStatus(400, () -> handler.handleDownloadRequest("cafe\u0301/file"));
        assertStatus(400, () -> handler.handleUploadRequest("cafe\u0301/file", new byte[]{9}));
        assertArrayEquals(new byte[]{7}, handler.handleDownloadRequest("caf\u00e9/file"));
    }

    @Test
    void unavailableAuditStorePreventsFileMutation() throws Exception {
        LocalFileRequestHandler handler = handler(false, 1024);
        store.failBegin = true;
        assertStatus(503, () -> handler.handleUploadRequest("unlogged/file", new byte[]{1}));
        assertFalse(Files.exists(temporary.resolve("storage/unlogged")));
        assertEquals(0, store.entries.size());
    }

    @Test
    void unavailableAuthorizationFailsClosedAndLogs503() throws Exception {
        LocalFileRequestHandler handler = handler(true, 1024);
        store.failAuthorization = true;
        assertStatus(503, () -> handler.handleUploadRequest("private", new byte[]{1}));
        assertEquals(503, store.entries.get(0).status);
        assertFalse(Files.exists(temporary.resolve("storage/private")));
    }

    @Test
    void outcomeLoggingFailureReturns503AndLeavesTheAttemptPending() throws Exception {
        LocalFileRequestHandler handler = handler(false, 1024);
        store.failFinish = true;
        assertStatus(503, () -> handler.handleUploadRequest("written", new byte[]{1}));
        assertArrayEquals(new byte[]{1}, Files.readAllBytes(temporary.resolve("storage/written")));
        assertEquals(0, store.entries.get(0).status);
    }

    @Test
    void sizeLimitsRejectUploadsBeforeReplacingAndBoundDownloads() throws Exception {
        LocalFileRequestHandler handler = handler(false, 2);
        handler.handleUploadRequest("file", new byte[]{1, 2});
        assertStatus(413, () -> handler.handleUploadRequest("file", new byte[]{3, 4, 5}));
        assertArrayEquals(new byte[]{1, 2}, handler.handleDownloadRequest("file"));
        Files.write(temporary.resolve("storage/large"), new byte[]{1, 2, 3});
        assertStatus(413, () -> handler.handleDownloadRequest("large"));
        assertEquals(413, store.entries.get(1).status);
        assertEquals(413, store.entries.get(3).status);
    }

    @Test
    void encryptedFilesRequireThePasswordAlongsidePermissionsAndAuthenticateTheirBytes() throws Exception {
        LocalFileRequestHandler handler = handler(true, 4);
        var context = FileRequestContext.ANONYMOUS;
        char[] password = "encryption password".toCharArray();
        char[] wrong = "wrong password".toCharArray();
        byte[] contents = {1, 2, 3, 4};
        Path file = temporary.resolve("storage/protected");
        Files.write(file, contents);
        assertArrayEquals(contents, handler.handleDownloadRequest("protected"));
        handler.handleUploadRequest("protected", contents, context, password);
        byte[] ciphertext = Files.readAllBytes(file);
        assertEquals(contents.length + FileEncryption.TAG_BYTES, ciphertext.length);
        assertEquals(contents.length, store.entries.getLast().bytes);

        assertStatus(403, () -> handler.handleDownloadRequest("protected"));
        assertStatus(403, () -> handler.handleDownloadRequest("protected", context, wrong));
        assertStatus(403, () -> handler.handleUploadRequest("protected", new byte[0]));
        assertStatus(403, () -> handler.handleUploadRequest("protected", new byte[0], context, wrong));
        assertArrayEquals(ciphertext, Files.readAllBytes(file));

        store.allowed = false;
        assertStatus(403, () -> handler.handleDownloadRequest("protected", context, password));
        assertStatus(403, () -> handler.handleUploadRequest("protected", new byte[0], context, password));
        store.allowed = true;

        LocalFileRequestHandler restarted = handler(true, 4);
        assertArrayEquals(contents, restarted.handleDownloadRequest("protected", context, password));
        assertEquals(contents.length, store.entries.getLast().bytes);
        restarted.handleUploadRequest("protected", contents, context, password);
        assertFalse(Arrays.equals(ciphertext, Files.readAllBytes(file)));

        ciphertext = Files.readAllBytes(file);
        ciphertext[0] ^= 1;
        Files.write(file, ciphertext);
        assertStatus(500, () -> restarted.handleDownloadRequest("protected", context, password));
        assertEquals(0, store.entries.getLast().bytes);
    }

    private void assertStatus(int status, IoAction action) {
        FileTransferException error = assertThrows(FileTransferException.class, action::run);
        assertEquals(status, error.statusCode());
    }

    /**
     * Represents a file operation that may throw an I/O error.
     *
     * @author Landon McCaslin
     * @version 1.0.0
     */
    @FunctionalInterface
    private interface IoAction {
        void run() throws IOException;
    }

    /**
     * Captures the request and outcome of a file access attempt.
     *
     * @author Landon McCaslin
     * @version 1.0.0
     */
    private static final class Entry {
        final String path;
        final String operation;
        final FileRequestContext context;
        int status;
        long bytes;

        Entry(String path, String operation, FileRequestContext context) {
            this.path = path;
            this.operation = operation;
            this.context = context;
        }
    }

    /**
     * Records audit entries and simulates authorization and database outcomes.
     *
     * @author Landon McCaslin
     * @version 1.0.0
     */
    private static final class RecordingStore implements FileAccessStore {
        final List<Entry> entries = new ArrayList<>();
        final List<String> authorizedRequests = new ArrayList<>();
        boolean allowed = true;
        boolean failBegin;
        boolean failFinish;
        boolean failAuthorization;
        int authorizationChecks;
        FileRequestContext lastAuthorizedContext;

        @Override
        public boolean isAllowed(String path, String operation, FileRequestContext context) throws SQLException {
            authorizationChecks++;
            authorizedRequests.add(path + ":" + operation);
            lastAuthorizedContext = context;
            if (failAuthorization) {
                throw new SQLException("Unavailable");
            }
            return allowed;
        }

        @Override
        public long beginAccess(String path, String operation, FileRequestContext context) throws SQLException {
            if (failBegin) {
                throw new SQLException("Unavailable");
            }
            entries.add(new Entry(path, operation, context));
            return entries.size();
        }

        @Override
        public void finishAccess(long requestId, int statusCode, long byteCount) throws SQLException {
            if (failFinish) {
                throw new SQLException("Unavailable");
            }
            Entry entry = entries.get((int) requestId - 1);
            entry.status = statusCode;
            entry.bytes = byteCount;
        }
    }
}
