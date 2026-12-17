package org.storage;

import javax.crypto.Cipher;
import javax.crypto.KDF;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.HKDFParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.UserDefinedFileAttributeView;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;

import static java.nio.charset.StandardCharsets.US_ASCII;

/**
 * Versioned encryption metadata travels with the file through an atomic rename.
 *
 * @author Landon McCaslin
 * @version 1.0.0
 */
final class FileEncryption {
    static final int TAG_BYTES = 16;
    private static final String ATTRIBUTE = "cpws.encryption";
    private static final byte VERSION = 1;
    private static final int SALT_BYTES = 16;
    private static final int NONCE_BYTES = 12;
    private static final int PARAMETERS_BYTES = 1 + SALT_BYTES + NONCE_BYTES;
    private static final int METADATA_BYTES = PARAMETERS_BYTES + 32;
    private static final int ITERATIONS = 600_000;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final byte[] metadata;

    private FileEncryption(byte[] metadata) {
        this.metadata = metadata;
    }

    static FileEncryption read(Path file) throws IOException {
        UserDefinedFileAttributeView attributes = attributes(file);
        if (attributes == null || !attributes.list().contains(ATTRIBUTE)) {
            return null;
        }
        ByteBuffer encoded = ByteBuffer.allocate(METADATA_BYTES);
        if (attributes.read(ATTRIBUTE, encoded) != METADATA_BYTES || encoded.get(0) != VERSION) {
            throw new IOException("Invalid file encryption metadata.");
        }
        return new FileEncryption(encoded.array());
    }

    static void write(Path file, byte[] contents, char[] password) throws IOException {
        UserDefinedFileAttributeView attributes = attributes(file);
        if (attributes == null) {
            throw new FileTransferException(503, "Storage does not support encrypted uploads.");
        }
        byte[] parameters = new byte[PARAMETERS_BYTES];
        RANDOM.nextBytes(parameters);
        parameters[0] = VERSION;
        FileEncryption encryption = new FileEncryption(Arrays.copyOf(parameters, METADATA_BYTES));
        try {
            Keys keys = encryption.deriveKeys(password);
            byte[] verifier = encryption.verifier(keys.access());
            System.arraycopy(verifier, 0, encryption.metadata, PARAMETERS_BYTES, verifier.length);
            byte[] encrypted = encryption.cipher(Cipher.ENCRYPT_MODE, keys.contents()).doFinal(contents);
            Files.write(file, encrypted);
            if (attributes.write(ATTRIBUTE, ByteBuffer.wrap(encryption.metadata)) != METADATA_BYTES) {
                throw new IOException("Incomplete file encryption metadata.");
            }
        } catch (GeneralSecurityException e) {
            throw new IOException("Unable to encrypt file.", e);
        }
    }

    void authorizeReplacement(char[] password) throws IOException {
        authorize(password);
    }

    Cipher decryptor(char[] password) throws IOException {
        SecretKey contentsKey = authorize(password);
        try {
            return cipher(Cipher.DECRYPT_MODE, contentsKey);
        } catch (GeneralSecurityException e) {
            throw new IOException("Unable to initialize file decryption.", e);
        }
    }

    private SecretKey authorize(char[] password) throws IOException {
        if (password != null) {
            try {
                Keys keys = deriveKeys(password);
                byte[] expected = Arrays.copyOfRange(metadata, PARAMETERS_BYTES, METADATA_BYTES);
                if (MessageDigest.isEqual(expected, verifier(keys.access()))) {
                    return keys.contents();
                }
            } catch (GeneralSecurityException e) {
                throw new IOException("Unable to verify file password.", e);
            }
        }
        throw new FileTransferException(403, "File password required or incorrect.");
    }

    private Keys deriveKeys(char[] password) throws GeneralSecurityException {
        byte[] salt = Arrays.copyOfRange(metadata, 1, 1 + SALT_BYTES);
        PBEKeySpec spec = new PBEKeySpec(password, salt, ITERATIONS, 256);
        try {
            SecretKey master = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec);
            KDF kdf = KDF.getInstance("HKDF-SHA256");
            return new Keys(
                kdf.deriveKey("AES", HKDFParameterSpec.expandOnly(master, "cpws/v1/contents".getBytes(US_ASCII), 32)),
                kdf.deriveKey("HmacSHA256", HKDFParameterSpec.expandOnly(master, "cpws/v1/access".getBytes(US_ASCII), 32)));
        } finally {
            spec.clearPassword();
        }
    }

    private byte[] verifier(SecretKey accessKey) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(accessKey);
        mac.update(metadata, 0, PARAMETERS_BYTES);
        return mac.doFinal();
    }

    private Cipher cipher(int mode, SecretKey contentsKey) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, contentsKey, new GCMParameterSpec(TAG_BYTES * Byte.SIZE, metadata,
            1 + SALT_BYTES, NONCE_BYTES));
        cipher.updateAAD(metadata);
        return cipher;
    }

    private static UserDefinedFileAttributeView attributes(Path file) throws IOException {
        if (!Files.getFileStore(file).supportsFileAttributeView(UserDefinedFileAttributeView.class)) {
            return null;
        }
        return Files.getFileAttributeView(file, UserDefinedFileAttributeView.class, LinkOption.NOFOLLOW_LINKS);
    }

    /**
     * Pairs the keys for file encryption and password verification.
     *
     * @param contents the key used to encrypt file contents
     * @param access the key used to verify the password
     * @author Landon McCaslin
     * @version 1.0.0
     */
    private record Keys(SecretKey contents, SecretKey access) {}
}
