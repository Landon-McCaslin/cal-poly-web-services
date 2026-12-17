package org.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.Objects;
import java.util.Properties;

/**
 * MySQL-backed access permissions and transfer audit records.
 *
 * @author Landon McCaslin
 * @version 1.0.0
 */
public final class JdbcFileAccessStore implements FileAccessStore {
    private final String jdbcUrl;
    private final Properties connectionProperties;

    public JdbcFileAccessStore(String jdbcUrl, String username, String password) {
        this.jdbcUrl = Objects.requireNonNull(jdbcUrl, "A MySQL JDBC URL is required");
        if (!jdbcUrl.startsWith("jdbc:mysql:")) {
            throw new IllegalArgumentException("The JDBC URL must use MySQL");
        }
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("A MySQL username is required");
        }
        connectionProperties = new Properties();
        connectionProperties.setProperty("user", username);
        connectionProperties.setProperty("password", Objects.requireNonNull(password, "A MySQL password is required"));
        connectionProperties.setProperty("connectTimeout", "5000");
        connectionProperties.setProperty("socketTimeout", "5000");
    }

    /** Create tables in an existing database. Safe to call on every server startup. */
    public void initializeSchema() throws SQLException {
        String schema;
        try (InputStream source = JdbcFileAccessStore.class.getResourceAsStream("/db/schema.sql")) {
            if (source == null) {
                throw new SQLException("The bundled database schema is missing");
            }
            schema = new String(source.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new SQLException("Could not read the bundled database schema", e);
        }

        try (Connection connection = connect(); Statement statement = connection.createStatement()) {
            for (String sql : schema.split(";")) {
                if (!sql.isBlank()) {
                    statement.executeUpdate(sql);
                }
            }
        }
    }

    @Override
    public boolean isAllowed(String path, String operation, FileRequestContext context) throws SQLException {
        String permissionColumn = switch (operation) {
            case "UPLOAD" -> "can_upload";
            case "DOWNLOAD" -> "can_download";
            default -> throw new IllegalArgumentException("Unknown file operation");
        };
        if (context.tokenHash() == null) {
            return false;
        }

        // The extra binary comparison prevents MySQL's padded string comparisons from
        // granting access to a distinct filename containing trailing spaces.
        String sql = "SELECT " + permissionColumn + " FROM file_access_permissions "
            + "WHERE file_path = ? AND token_hash = ? "
            + "AND CAST(file_path AS BINARY) = CAST(? AS BINARY)";
        try (Connection connection = connect(); PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, path);
            statement.setString(2, context.tokenHash());
            statement.setString(3, path);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() && result.getBoolean(1);
            }
        }
    }

    @Override
    public long beginAccess(String path, String operation, FileRequestContext context) throws SQLException {
        if (!"UPLOAD".equals(operation) && !"DOWNLOAD".equals(operation)) {
            throw new IllegalArgumentException("Unknown file operation");
        }
        String sql = "INSERT INTO file_access_log (file_path, operation, token_hash, remote_address) "
            + "VALUES (?, ?, ?, ?)";
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, path);
            statement.setString(2, operation);
            if (context.tokenHash() == null) {
                statement.setNull(3, Types.CHAR);
            } else {
                statement.setString(3, context.tokenHash());
            }
            statement.setString(4, context.remoteAddress());
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("The access attempt did not receive an audit ID");
                }
                return keys.getLong(1);
            }
        }
    }

    @Override
    public void finishAccess(long requestId, int statusCode, long byteCount) throws SQLException {
        String sql = "UPDATE file_access_log SET status_code = ?, byte_count = ?, "
            + "completed_at = CURRENT_TIMESTAMP WHERE id = ? AND status_code IS NULL";
        try (Connection connection = connect(); PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, statusCode);
            statement.setLong(2, byteCount);
            statement.setLong(3, requestId);
            if (statement.executeUpdate() != 1) {
                throw new SQLException("The access attempt could not be completed");
            }
        }
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(jdbcUrl, connectionProperties);
    }
}
