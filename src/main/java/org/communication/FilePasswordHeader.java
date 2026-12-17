package org.communication;

import org.storage.FileTransferException;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * Wire format for file passwords, which are separate from bearer credentials.
 *
 * @author Landon McCaslin
 * @version 1.0.0
 */
final class FilePasswordHeader {
    static final String NAME = "X-CPWS-File-Password";
    private static final int MAX_BYTES = 1024;
    private static final int MAX_ENCODED_LENGTH = (MAX_BYTES * 4 + 2) / 3;

    private FilePasswordHeader() {}

    static String encode(String password) throws CharacterCodingException, FileTransferException {
        ByteBuffer bytes = UTF_8.newEncoder().encode(CharBuffer.wrap(password));
        try {
            validateLength(bytes.remaining());
            return UTF_8.decode(Base64.getUrlEncoder().withoutPadding().encode(bytes)).toString();
        } finally {
            Arrays.fill(bytes.array(), (byte) 0);
        }
    }

    static char[] decode(List<String> headers) throws FileTransferException {
        if (headers == null) {
            return null;
        }
        if (headers.size() != 1 || headers.getFirst().length() > MAX_ENCODED_LENGTH) {
            throw invalid();
        }
        String encoded = headers.getFirst();
        if (!encoded.matches("[A-Za-z0-9_-]+")) {
            throw invalid();
        }
        try {
            byte[] bytes = Base64.getUrlDecoder().decode(encoded);
            try {
                validateLength(bytes.length);
                CharBuffer password = UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes));
                try {
                    char[] result = new char[password.remaining()];
                    password.get(result);
                    return result;
                } finally {
                    Arrays.fill(password.array(), '\0');
                }
            } finally {
                Arrays.fill(bytes, (byte) 0);
            }
        } catch (IllegalArgumentException | CharacterCodingException e) {
            throw invalid();
        }
    }

    private static void validateLength(int length) throws FileTransferException {
        if (length == 0 || length > MAX_BYTES) {
            throw invalid();
        }
    }

    private static FileTransferException invalid() {
        return new FileTransferException(400, "Expected one file password as 1 to 1024 UTF-8 bytes encoded in base64url.");
    }
}
