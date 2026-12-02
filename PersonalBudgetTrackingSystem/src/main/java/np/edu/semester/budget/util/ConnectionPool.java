package np.edu.semester.budget.util;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * A small fixed-size JDBC connection pool, so a connection is not opened for every query.
 * Connections are created lazily, validated before reuse, and returned through {@link Lease#close()}.
 * (It deliberately has no third-party dependency; HikariCP could replace it behind the same two calls.)
 */
public final class ConnectionPool implements AutoCloseable {

    @FunctionalInterface
    public interface ConnectionFactory {
        Connection create() throws SQLException;
    }

    private static final long WAIT_SECONDS = 15;

    private final ConnectionFactory factory;
    private final BlockingQueue<Connection> idle;
    private final Semaphore permits;
    private volatile boolean closed;

    public ConnectionPool(ConnectionFactory factory, int size) {
        this.factory = factory;
        this.idle = new ArrayBlockingQueue<>(size);
        this.permits = new Semaphore(size, true);
    }

    /** Borrows a connection, waiting up to 15 seconds if all are in use. */
    public Lease lease() throws SQLException {
        if (closed) {
            throw new SQLException("The connection pool is closed.");
        }
        try {
            if (!permits.tryAcquire(WAIT_SECONDS, TimeUnit.SECONDS)) {
                throw new SQLException("Timed out waiting for a free database connection.");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SQLException("Interrupted while waiting for a database connection.", e);
        }
        try {
            Connection c = idle.poll();
            while (c != null && !usable(c)) {
                closeQuietly(c);
                c = idle.poll();
            }
            if (c == null) {
                c = factory.create();
            }
            c.setAutoCommit(true);
            return new Lease(c);
        } catch (SQLException | RuntimeException e) {
            permits.release();
            throw e;
        }
    }

    @Override
    public void close() {
        closed = true;
        Connection c;
        while ((c = idle.poll()) != null) {
            closeQuietly(c);
        }
    }

    private void giveBack(Connection c) {
        try {
            if (!c.isClosed()) {
                if (!c.getAutoCommit()) {
                    c.rollback();
                    c.setAutoCommit(true);
                }
                if (closed || !idle.offer(c)) {
                    closeQuietly(c);
                }
            }
        } catch (SQLException e) {
            closeQuietly(c);
        } finally {
            permits.release();
        }
    }

    private static boolean usable(Connection c) {
        try {
            return !c.isClosed() && c.isValid(2);
        } catch (SQLException e) {
            return false;
        }
    }

    private static void closeQuietly(Connection c) {
        try {
            c.close();
        } catch (SQLException ignored) {
            // nothing useful to do
        }
    }

    /** A borrowed connection. Closing it returns it to the pool. */
    public final class Lease implements AutoCloseable {
        private final Connection connection;
        private final AtomicBoolean released = new AtomicBoolean();

        private Lease(Connection connection) {
            this.connection = connection;
        }

        public Connection connection() {
            return connection;
        }

        @Override
        public void close() {
            if (released.compareAndSet(false, true)) {
                giveBack(connection);
            }
        }
    }
}
