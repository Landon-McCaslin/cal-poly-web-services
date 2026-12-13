package org.storage;

/** Request identity for access checks and auditing. Tokens are stored only as SHA-256 hashes. */
public record FileRequestContext(String tokenHash, String remoteAddress) {
    public static final FileRequestContext ANONYMOUS = new FileRequestContext(null, "unknown");
}
