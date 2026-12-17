package org.storage;

import org.communication.Communicator;
import org.communication.CommunicatorServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HexFormat;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Opt-in tests against a real, existing MySQL database. All test rows use a unique path prefix.
 *
 * @author Landon McCaslin
 * @version 1.0.0
 */
class JdbcFileAccessStoreIntegrationTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void persistsPendingAndCompletedAuditAcrossConnections() throws Exception {
        try (TestDatabase database = database()) {
            String path = database.prefix + "audit.bin";
            FileRequestContext context = new FileRequestContext("a".repeat(64), "127.0.0.1");
            long id = database.store.beginAccess(path, "UPLOAD", context);

            try (Connection connection = database.connect();
                 PreparedStatement query = connection.prepareStatement("SELECT * FROM file_access_log WHERE id = ?")) {
                query.setLong(1, id);
                try (ResultSet result = query.executeQuery()) {
                    assertTrue(result.next());
                    assertEquals(path, result.getString("file_path"));
                    assertEquals("UPLOAD", result.getString("operation"));
                    assertEquals(context.tokenHash(), result.getString("token_hash"));
                    assertEquals(context.remoteAddress(), result.getString("remote_address"));
                    assertNull(result.getObject("status_code"));
                    assertNull(result.getTimestamp("completed_at"));
                    assertNotNull(result.getTimestamp("started_at"));
                    assertEquals(0, result.getLong("byte_count"));
                }
            }

            database.store.finishAccess(id, 200, 17);
            try (Connection connection = database.connect();
                 PreparedStatement query = connection.prepareStatement("SELECT * FROM file_access_log WHERE id = ?")) {
                query.setLong(1, id);
                try (ResultSet result = query.executeQuery()) {
                    assertTrue(result.next());
                    assertEquals(200, result.getInt("status_code"));
                    assertEquals(17, result.getLong("byte_count"));
                    assertNotNull(result.getTimestamp("completed_at"));
                }
            }
            assertThrows(SQLException.class, () -> database.store.finishAccess(id, 500, 0));
        }
    }

    @Test
    void permissionsRequireExactPathTokenAndOperation() throws Exception {
        try (TestDatabase database = database()) {
            String path = database.prefix + "File.bin";
            FileRequestContext context = new FileRequestContext("a".repeat(64), "127.0.0.1");
            assertFalse(database.store.isAllowed(path, "DOWNLOAD", context));
            database.grant(path, context.tokenHash(), false, true);
            assertTrue(database.store.isAllowed(path, "DOWNLOAD", context));
            assertFalse(database.store.isAllowed(path, "UPLOAD", context));
            assertFalse(database.store.isAllowed(path, "DOWNLOAD", FileRequestContext.ANONYMOUS));
            assertFalse(database.store.isAllowed(path, "DOWNLOAD", new FileRequestContext("b".repeat(64), "127.0.0.1")));
            assertFalse(database.store.isAllowed(database.prefix + "file.bin", "DOWNLOAD", context));
            assertFalse(database.store.isAllowed(path + " ", "DOWNLOAD", context));

            database.grant(path, context.tokenHash(), true, false);
            assertTrue(database.store.isAllowed(path, "UPLOAD", context));
            assertFalse(database.store.isAllowed(path, "DOWNLOAD", context));

            String quotedPath = database.prefix + "quote'; DROP TABLE file_access_log; --.bin";
            database.grant(quotedPath, context.tokenHash(), true, true);
            assertTrue(database.store.isAllowed(quotedPath, "UPLOAD", context));
            long id = database.store.beginAccess(quotedPath, "DOWNLOAD", context);
            database.store.finishAccess(id, 404, 0);
            try (Connection connection = database.connect();
                 PreparedStatement query = connection.prepareStatement("SELECT file_path FROM file_access_log WHERE id = ?")) {
                query.setLong(1, id);
                try (ResultSet result = query.executeQuery()) {
                    assertTrue(result.next());
                    assertEquals(quotedPath, result.getString(1));
                }
            }
        }
    }

    @Test
    void transfersThroughHttpWithMysqlPermissionsAndAudit() throws Exception {
        try (TestDatabase database = database()) {
            String token = UUID.randomUUID().toString();
            String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(token.getBytes(StandardCharsets.UTF_8)));
            String path = database.prefix + "binary %?# café.bin";
            byte[] bytes = new byte[] {0, 1, 2, 127, (byte) 128, (byte) 255};
            Path source = temporaryDirectory.resolve("source.bin");
            Files.write(source, bytes);
            LocalFileRequestHandler handler = new LocalFileRequestHandler(
                temporaryDirectory.resolve("storage"), database.store, true, 1024);
            try (CommunicatorServer server = new CommunicatorServer("127.0.0.1", 0, handler, 1024);
                 Communicator client = new Communicator("127.0.0.1", server.getPort(), token)) {
                IOException denied = assertThrows(IOException.class, () -> client.uploadFile(source.toString(), path));
                assertTrue(denied.getMessage().contains("403"));
                assertFalse(Files.exists(temporaryDirectory.resolve("storage").resolve(path)));

                database.grant(path, hash, true, true);
                client.uploadFile(source.toString(), path);
                assertArrayEquals(bytes, client.downloadFile(path));
                assertArrayEquals(bytes, Files.readAllBytes(temporaryDirectory.resolve("storage").resolve(path)));
            }

            try (Connection connection = database.connect();
                 PreparedStatement query = connection.prepareStatement(
                     "SELECT operation, status_code, byte_count, token_hash, completed_at "
                         + "FROM file_access_log WHERE file_path = ? ORDER BY id")) {
                query.setString(1, path);
                try (ResultSet result = query.executeQuery()) {
                    assertAuditRow(result, "UPLOAD", 403, 0, hash);
                    assertAuditRow(result, "UPLOAD", 200, bytes.length, hash);
                    assertAuditRow(result, "DOWNLOAD", 200, bytes.length, hash);
                    assertFalse(result.next());
                }
            }
        }
    }

    private static void assertAuditRow(ResultSet result, String operation, int status, long bytes, String hash)
            throws SQLException {
        assertTrue(result.next());
        assertEquals(operation, result.getString("operation"));
        assertEquals(status, result.getInt("status_code"));
        assertEquals(bytes, result.getLong("byte_count"));
        assertEquals(hash, result.getString("token_hash"));
        assertNotNull(result.getTimestamp("completed_at"));
    }

    private static TestDatabase database() throws SQLException {
        String url = System.getenv("CPWS_TEST_DB_URL");
        assumeTrue(url != null && !url.isBlank(), "Set CPWS_TEST_DB_URL to run real MySQL integration tests");
        String user = System.getenv("CPWS_TEST_DB_USER");
        String password = System.getenv("CPWS_TEST_DB_PASSWORD");
        assertNotNull(user, "CPWS_TEST_DB_USER is required when CPWS_TEST_DB_URL is set");
        assertNotNull(password, "CPWS_TEST_DB_PASSWORD is required when CPWS_TEST_DB_URL is set");
        JdbcFileAccessStore store = new JdbcFileAccessStore(url, user, password);
        store.initializeSchema();
        store.initializeSchema();
        return new TestDatabase(url, user, password, "cpws-test-" + UUID.randomUUID() + "/", store);
    }

    /**
     * Provides MySQL test connections and cleans up rows under the test's unique path prefix.
     *
     * @param url the JDBC connection URL
     * @param user the database user
     * @param password the database password
     * @param prefix the path prefix for test rows
     * @param store the access store backed by the test database
     * @author Landon McCaslin
     * @version 1.0.0
     */
    private record TestDatabase(String url, String user, String password, String prefix, JdbcFileAccessStore store)
            implements AutoCloseable {
        Connection connect() throws SQLException {
            return DriverManager.getConnection(url, user, password);
        }

        void grant(String path, String hash, boolean upload, boolean download) throws SQLException {
            try (Connection connection = connect();
                 PreparedStatement statement = connection.prepareStatement(
                     "REPLACE INTO file_access_permissions (file_path, token_hash, can_upload, can_download) VALUES (?, ?, ?, ?)")) {
                statement.setString(1, path);
                statement.setString(2, hash);
                statement.setBoolean(3, upload);
                statement.setBoolean(4, download);
                statement.executeUpdate();
            }
        }

        @Override
        public void close() throws SQLException {
            // try-with-resources invokes this cleanup even when an assertion or transfer fails.
            // UUID prefixes contain no LIKE wildcards and identify only this test's rows.
            try (Connection connection = connect();
                 PreparedStatement logs = connection.prepareStatement("DELETE FROM file_access_log WHERE file_path LIKE ?");
                 PreparedStatement permissions = connection.prepareStatement("DELETE FROM file_access_permissions WHERE file_path LIKE ?")) {
                logs.setString(1, prefix + "%");
                logs.executeUpdate();
                permissions.setString(1, prefix + "%");
                permissions.executeUpdate();
            }
        }
    }
}
