package org.storage;

import org.communication.FileRequestHandler;

import javax.crypto.Cipher;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.sql.SQLException;
import java.text.Normalizer;
import java.util.Objects;

/**
 * Stores files under one directory, supports password-based encryption, and audits each transfer attempt.
 *
 * @author Landon McCaslin
 * @version 1.1.0
 */
public final class LocalFileRequestHandler implements FileRequestHandler {
    private final Path root;
    private final FileAccessStore accessStore;
    private final boolean authorizationRequired;
    private final int maxFileBytes;
    private final Object storageLock = new Object();

    public LocalFileRequestHandler(Path root, FileAccessStore accessStore,
                                   boolean authorizationRequired, long maxFileBytes) throws IOException {
        if (maxFileBytes < 0 || maxFileBytes > Integer.MAX_VALUE - 1) {
            throw new IllegalArgumentException("Maximum file size must be between 0 and 2147483646 bytes.");
        }
        this.accessStore = Objects.requireNonNull(accessStore, "accessStore");
        this.authorizationRequired = authorizationRequired;
        this.maxFileBytes = (int) maxFileBytes;
        Files.createDirectories(root);
        this.root = root.toRealPath();
    }

    @Override
    public byte[] handleDownloadRequest(String path) throws IOException {
        return handleDownloadRequest(path, FileRequestContext.ANONYMOUS);
    }

    @Override
    public byte[] handleDownloadRequest(String path, FileRequestContext context) throws IOException {
        return handleDownloadRequest(path, context, null);
    }

    @Override
    public byte[] handleDownloadRequest(String path, FileRequestContext context, char[] password) throws IOException {
        return transfer(path, null, false, context, password);
    }

    @Override
    public void handleUploadRequest(String path, byte[] contents) throws IOException {
        handleUploadRequest(path, contents, FileRequestContext.ANONYMOUS);
    }

    @Override
    public void handleUploadRequest(String path, byte[] contents, FileRequestContext context) throws IOException {
        handleUploadRequest(path, contents, context, null);
    }

    @Override
    public void handleUploadRequest(String path, byte[] contents, FileRequestContext context, char[] password)
            throws IOException {
        transfer(path, contents, true, context, password);
    }

    private byte[] transfer(String path, byte[] contents, boolean upload, FileRequestContext context, char[] password)
            throws IOException {
        String operation = upload ? "UPLOAD" : "DOWNLOAD";
        long requestId;
        try {
            requestId = accessStore.beginAccess(logPath(path), operation, context);
        } catch (SQLException e) {
            throw failure(503, "File access logging is unavailable.", e);
        }

        byte[] result = new byte[0];
        long byteCount = 0;
        FileTransferException error = null;
        try {
            Path relative = validatePath(path);
            if (authorizationRequired && !accessStore.isAllowed(path, operation, context)) {
                throw new FileTransferException(403, "File access denied.");
            }
            if (password != null && password.length == 0) {
                throw new FileTransferException(400, "File password must be nonempty.");
            }
            // Keep filename checks and writes together: case-insensitive filesystems
            // must not let simultaneous uploads create two logical names for one file.
            synchronized (storageLock) {
                if (upload) {
                    if (contents == null) {
                        throw new FileTransferException(400, "An upload body is required.");
                    }
                    checkSize(contents.length);
                    writeFile(relative, contents, password);
                    byteCount = contents.length;
                } else {
                    result = readFile(relative, password);
                    byteCount = result.length;
                }
            }
        } catch (FileTransferException e) {
            error = e;
        } catch (SQLException e) {
            error = failure(503, "File authorization is unavailable.", e);
        } catch (NoSuchFileException e) {
            error = failure(404, "File not found.", e);
        } catch (IOException e) {
            error = failure(500, "File storage is unavailable.", e);
        }

        try {
            accessStore.finishAccess(requestId, error == null ? 200 : error.statusCode(), byteCount);
        } catch (SQLException e) {
            // A completed write cannot be rolled back if recording its outcome fails.
            FileTransferException loggingError = failure(503, "File access logging is unavailable.", e);
            if (error != null) {
                loggingError.addSuppressed(error);
            }
            throw loggingError;
        }
        if (error != null) {
            throw error;
        }
        return result;
    }

    private Path validatePath(String path) throws FileTransferException {
        if (path == null || path.isEmpty() || path.length() > 512 || path.indexOf('\\') >= 0
                || path.chars().anyMatch(Character::isISOControl)) {
            throw new FileTransferException(400, "Invalid file path.");
        }
        if (authorizationRequired && !Normalizer.isNormalized(path, Normalizer.Form.NFC)) {
            throw new FileTransferException(400, "Authorized file paths must use NFC Unicode normalization.");
        }
        for (String segment : path.split("/", -1)) {
            if (segment.isEmpty() || segment.equals(".") || segment.equals("..")) {
                throw new FileTransferException(400, "Use a relative file path without dot segments.");
            }
        }
        try {
            Path relative = Path.of(path);
            if (relative.isAbsolute() || !root.resolve(relative).normalize().startsWith(root)) {
                throw new FileTransferException(400, "File path must stay within storage.");
            }
            return relative;
        } catch (InvalidPathException e) {
            throw failure(400, "Invalid file path.", e);
        }
    }

    private byte[] readFile(Path relative, char[] password) throws IOException {
        Path file = resolveFile(relative, false);
        if (!Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new FileTransferException(404, "File not found.");
        }
        requireRegularFile(file);
        FileEncryption encryption = FileEncryption.read(file);
        Cipher decryptor = encryption == null ? null : encryption.decryptor(password);
        int limit = decryptor == null ? maxFileBytes : (int) Math.min(
            (long) maxFileBytes + FileEncryption.TAG_BYTES, Integer.MAX_VALUE - 1);
        checkSize(Files.size(file), limit);
        try (InputStream input = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
            byte[] bytes = input.readNBytes(limit + 1);
            checkSize(bytes.length, limit);
            return decryptor == null ? bytes : decryptor.doFinal(bytes);
        } catch (GeneralSecurityException e) {
            throw new IOException("Encrypted file failed authentication.", e);
        }
    }

    private void writeFile(Path relative, byte[] contents, char[] password) throws IOException {
        Path file = resolveFile(relative, true);
        if (Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
            requireRegularFile(file);
            FileEncryption encryption = FileEncryption.read(file);
            if (encryption != null) {
                encryption.authorizeReplacement(password);
            }
        }
        Path temporary = Files.createTempFile(file.getParent(), ".upload-", ".tmp");
        try {
            if (password == null) {
                Files.write(temporary, contents);
            } else {
                checkSize(contents.length, Integer.MAX_VALUE - 1 - FileEncryption.TAG_BYTES);
                FileEncryption.write(temporary, contents, password);
            }
            // Recheck the path immediately before publishing the complete upload.
            resolveFile(relative, false);
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private Path resolveFile(Path relative, boolean createParents) throws IOException {
        Path current = root;
        rejectSymlink(current);
        for (int i = 0; i < relative.getNameCount(); i++) {
            current = current.resolve(relative.getName(i));
            rejectSymlink(current);
            if (authorizationRequired && Files.exists(current, LinkOption.NOFOLLOW_LINKS)) {
                requireExactName(current);
            }
            if (i < relative.getNameCount() - 1) {
                if (createParents && !Files.exists(current, LinkOption.NOFOLLOW_LINKS)) {
                    try {
                        Files.createDirectory(current);
                    } catch (java.nio.file.FileAlreadyExistsException e) {
                        // Another upload may have created the same parent directory.
                    }
                }
                rejectSymlink(current);
                if (Files.exists(current, LinkOption.NOFOLLOW_LINKS)
                        && !Files.isDirectory(current, LinkOption.NOFOLLOW_LINKS)) {
                    throw new FileTransferException(400, "A parent path is not a directory.");
                }
            }
        }
        return current;
    }

    private void rejectSymlink(Path file) throws FileTransferException {
        if (Files.isSymbolicLink(file)) {
            throw new FileTransferException(403, "Symbolic links are not allowed in file paths.");
        }
    }

    private void requireExactName(Path file) throws IOException {
        String requested = Normalizer.normalize(file.getFileName().toString(), Normalizer.Form.NFC);
        // Directory entries reveal the stored spelling even on filesystems where
        // an exists() check treats different case or Unicode spellings as aliases.
        try (var entries = Files.list(file.getParent())) {
            boolean matches = entries.anyMatch(entry -> Normalizer.normalize(
                entry.getFileName().toString(), Normalizer.Form.NFC).equals(requested));
            if (!matches) {
                throw new FileTransferException(403, "File path spelling must match the stored name exactly.");
            }
        }
    }

    private void requireRegularFile(Path file) throws FileTransferException {
        rejectSymlink(file);
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new FileTransferException(400, "Path does not name a regular file.");
        }
    }

    private void checkSize(long size) throws FileTransferException {
        checkSize(size, maxFileBytes);
    }

    private static void checkSize(long size, int limit) throws FileTransferException {
        if (size > limit) {
            throw new FileTransferException(413, "File exceeds the configured size limit.");
        }
    }

    private static String logPath(String path) {
        if (path == null) {
            return "";
        }
        int end = Math.min(path.length(), 512);
        if (end < path.length() && Character.isHighSurrogate(path.charAt(end - 1))) {
            end--;
        }
        return path.substring(0, end);
    }

    private static FileTransferException failure(int status, String message, Exception cause) {
        FileTransferException error = new FileTransferException(status, message);
        error.initCause(cause);
        return error;
    }
}
