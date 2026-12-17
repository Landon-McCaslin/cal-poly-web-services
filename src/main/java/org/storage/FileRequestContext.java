package org.storage;

/**
 * Request identity for access checks and auditing. Tokens are stored only as SHA-256 hashes.
 *
 * @param tokenHash the SHA-256 hash of the bearer token, or {@code null} for anonymous requests
 * @param remoteAddress the address of the requesting client
 * @author Landon McCaslin
 * @version 1.0.0
 */
public record FileRequestContext(String tokenHash, String remoteAddress) {
    public static final FileRequestContext ANONYMOUS = new FileRequestContext(null, "unknown");
}
