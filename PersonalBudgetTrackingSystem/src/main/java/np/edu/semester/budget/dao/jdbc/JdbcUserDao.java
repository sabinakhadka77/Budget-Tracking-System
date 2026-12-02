package np.edu.semester.budget.dao.jdbc;

import np.edu.semester.budget.dao.UserDAO;
import np.edu.semester.budget.model.User;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Optional;

import static np.edu.semester.budget.dao.jdbc.JdbcSupport.*;

public final class JdbcUserDao implements UserDAO {

    private static final String COLUMNS =
            "id, full_name, email, password_hash, failed_attempts, locked_until, created_at";

    private final JdbcTransactionManager tm;

    public JdbcUserDao(JdbcTransactionManager tm) {
        this.tm = tm;
    }

    @Override
    public int insert(User u) {
        return tm.withConnection(c -> JdbcSupport.insert(c,
                "INSERT INTO users (full_name, email, password_hash) VALUES (?, ?, ?)",
                ps -> {
                    ps.setString(1, u.fullName());
                    ps.setString(2, u.email());
                    ps.setString(3, u.passwordHash());
                }));
    }

    @Override
    public Optional<User> findByEmail(String email) {
        return tm.withConnection(c -> queryOne(c,
                "SELECT " + COLUMNS + " FROM users WHERE email = ?",
                ps -> ps.setString(1, email), JdbcUserDao::map));
    }

    @Override
    public Optional<User> findById(int id) {
        return tm.withConnection(c -> queryOne(c,
                "SELECT " + COLUMNS + " FROM users WHERE id = ?",
                ps -> ps.setInt(1, id), JdbcUserDao::map));
    }

    @Override
    public boolean emailTaken(String email, int exceptUserId) {
        return tm.withConnection(c -> queryOne(c,
                "SELECT COUNT(*) AS n FROM users WHERE email = ? AND id <> ?",
                ps -> {
                    ps.setString(1, email);
                    ps.setInt(2, exceptUserId);
                }, rs -> rs.getInt("n")).orElse(0) > 0);
    }

    @Override
    public void updateProfile(int userId, String fullName, String email) {
        tm.withConnection(c -> JdbcSupport.update(c,
                "UPDATE users SET full_name = ?, email = ? WHERE id = ?",
                ps -> {
                    ps.setString(1, fullName);
                    ps.setString(2, email);
                    ps.setInt(3, userId);
                }));
    }

    @Override
    public void updatePassword(int userId, String passwordHash) {
        tm.withConnection(c -> JdbcSupport.update(c,
                "UPDATE users SET password_hash = ? WHERE id = ?",
                ps -> {
                    ps.setString(1, passwordHash);
                    ps.setInt(2, userId);
                }));
    }

    @Override
    public void updateLoginState(int userId, int failedAttempts, LocalDateTime lockedUntil) {
        tm.withConnection(c -> JdbcSupport.update(c,
                "UPDATE users SET failed_attempts = ?, locked_until = ? WHERE id = ?",
                ps -> {
                    ps.setInt(1, failedAttempts);
                    setDateTime(ps, 2, lockedUntil);
                    ps.setInt(3, userId);
                }));
    }

    private static User map(ResultSet rs) throws SQLException {
        return new User(rs.getInt("id"), rs.getString("full_name"), rs.getString("email"),
                rs.getString("password_hash"), rs.getInt("failed_attempts"),
                getDateTime(rs, "locked_until"), getDateTime(rs, "created_at"));
    }
}
