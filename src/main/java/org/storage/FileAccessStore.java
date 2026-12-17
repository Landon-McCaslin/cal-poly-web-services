package org.storage;

import java.sql.SQLException;

/**
 * Persistent permissions and audit records for file transfers.
 *
 * @author Landon McCaslin
 * @version 1.0.0
 */
public interface FileAccessStore {
    boolean isAllowed(String path, String operation, FileRequestContext context) throws SQLException;

    /** Save an attempt before accessing storage; its status remains null until completion. */
    long beginAccess(String path, String operation, FileRequestContext context) throws SQLException;

    void finishAccess(long requestId, int statusCode, long byteCount) throws SQLException;
}
