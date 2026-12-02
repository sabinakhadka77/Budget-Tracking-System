package np.edu.semester.budget.util;

import np.edu.semester.budget.exception.DataAccessException;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Owns the connection pool for one database. Credentials come from {@link DbConfig}, never from source code. */
public final class Database implements AutoCloseable {

    private static final Logger LOG = Logger.getLogger(Database.class.getName());

    private final ConnectionPool pool;

    public Database(DbConfig config) {
        DriverManager.setLoginTimeout(10);
        this.pool = new ConnectionPool(
                () -> DriverManager.getConnection(config.url(), config.user(), config.password()),
                config.poolSize());
    }

    public ConnectionPool pool() {
        return pool;
    }

    /** Opens one connection to prove the settings work; throws a friendly DataAccessException if not. */
    public void verify() {
        try (ConnectionPool.Lease lease = pool.lease()) {
            if (!lease.connection().isValid(3)) {
                throw new SQLException("Connection is not valid");
            }
        } catch (SQLException e) {
            LOG.log(Level.SEVERE, "Database connection check failed", e);
            throw new DataAccessException("Cannot connect to the database. Check that MySQL is running, that "
                    + "database/schema.sql has been executed, and that db.properties has the right URL, user and password.", e);
        }
    }

    @Override
    public void close() {
        pool.close();
    }
}
