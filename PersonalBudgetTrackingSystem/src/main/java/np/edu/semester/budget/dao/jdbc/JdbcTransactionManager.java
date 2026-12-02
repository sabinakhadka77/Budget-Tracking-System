package np.edu.semester.budget.dao.jdbc;

import np.edu.semester.budget.dao.TransactionRunner;
import np.edu.semester.budget.exception.DataAccessException;
import np.edu.semester.budget.util.ConnectionPool;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The only class that decides which JDBC connection a DAO uses.
 * <ul>
 *   <li>Inside {@link #call}: all DAO calls on this thread share one connection, with auto-commit off;
 *       it commits when the work returns and rolls back if any exception escapes.</li>
 *   <li>Outside: each DAO call borrows a connection from the pool for that single statement.</li>
 * </ul>
 * SQL exceptions are translated to {@link DataAccessException} with a user-friendly message; the technical
 * detail goes to the log.
 */
public final class JdbcTransactionManager implements TransactionRunner {

    private static final Logger LOG = Logger.getLogger(JdbcTransactionManager.class.getName());

    @FunctionalInterface
    public interface SqlFunction<T, R> {
        R apply(T t) throws SQLException;
    }

    private final ConnectionPool pool;
    private final ThreadLocal<Connection> bound = new ThreadLocal<>();

    public JdbcTransactionManager(ConnectionPool pool) {
        this.pool = pool;
    }

    /** Used by DAOs. */
    public <R> R withConnection(SqlFunction<Connection, R> work) {
        Connection joined = bound.get();
        try {
            if (joined != null) {
                return work.apply(joined);
            }
            try (ConnectionPool.Lease lease = pool.lease()) {
                return work.apply(lease.connection());
            }
        } catch (SQLException e) {
            throw translate(e);
        }
    }

    @Override
    public <T> T call(Supplier<T> work) {
        if (bound.get() != null) {
            return work.get();
        }
        ConnectionPool.Lease lease;
        try {
            lease = pool.lease();
        } catch (SQLException e) {
            throw translate(e);
        }
        Connection connection = lease.connection();
        try {
            connection.setAutoCommit(false);
            bound.set(connection);
            T result = work.get();
            connection.commit();
            return result;
        } catch (SQLException e) {
            rollbackQuietly(connection);
            throw translate(e);
        } catch (RuntimeException | Error e) {
            rollbackQuietly(connection);
            throw e;
        } finally {
            bound.remove();
            lease.close();
        }
    }

    private static void rollbackQuietly(Connection c) {
        try {
            c.rollback();
        } catch (SQLException e) {
            LOG.log(Level.WARNING, "Rollback failed", e);
        }
    }

    static DataAccessException translate(SQLException e) {
        LOG.log(Level.SEVERE, "SQL error (state=" + e.getSQLState() + ", code=" + e.getErrorCode() + ")", e);
        if (e.getErrorCode() == 1062) {
            return new DataAccessException("That record already exists.", e, true);
        }
        String state = e.getSQLState();
        if ((state != null && state.startsWith("08")) || e.getClass().getSimpleName().contains("Communications")) {
            return new DataAccessException("Cannot reach the database. Check that MySQL is running and that "
                    + "db.properties is correct, then try again.", e);
        }
        if (e.getErrorCode() == 3819 || e.getErrorCode() == 4025) {
            return new DataAccessException("The database rejected the value (a check constraint failed).", e);
        }
        return new DataAccessException("The database could not complete the request. Please try again; "
                + "if it keeps happening, check the log file.", e);
    }
}
