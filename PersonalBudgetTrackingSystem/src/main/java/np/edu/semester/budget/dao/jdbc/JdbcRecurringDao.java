package np.edu.semester.budget.dao.jdbc;

import np.edu.semester.budget.dao.RecurringDAO;
import np.edu.semester.budget.model.Frequency;
import np.edu.semester.budget.model.RecurringTransaction;
import np.edu.semester.budget.model.TransactionType;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

import static np.edu.semester.budget.dao.jdbc.JdbcSupport.*;

public final class JdbcRecurringDao implements RecurringDAO {

    private static final String SELECT =
            "SELECT r.id, r.user_id, r.category_id, c.name AS category_name, r.type, r.amount, r.description, "
                    + "r.frequency, r.anchor_date, r.next_due_date, r.is_active "
                    + "FROM recurring_transactions r JOIN categories c ON c.id = r.category_id AND c.user_id = r.user_id ";

    private final JdbcTransactionManager tm;

    public JdbcRecurringDao(JdbcTransactionManager tm) {
        this.tm = tm;
    }

    @Override
    public int insert(RecurringTransaction r) {
        return tm.withConnection(c -> JdbcSupport.insert(c,
                "INSERT INTO recurring_transactions (user_id, category_id, type, amount, description, frequency, "
                        + "anchor_date, next_due_date, is_active) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                ps -> {
                    ps.setInt(1, r.userId());
                    ps.setInt(2, r.categoryId());
                    ps.setString(3, r.type().name());
                    ps.setBigDecimal(4, r.amount());
                    ps.setString(5, r.description());
                    ps.setString(6, r.frequency().name());
                    setDate(ps, 7, r.anchorDate());
                    setDate(ps, 8, r.nextDueDate());
                    ps.setBoolean(9, r.active());
                }));
    }

    @Override
    public List<RecurringTransaction> findAll(int userId) {
        return tm.withConnection(c -> query(c, SELECT + "WHERE r.user_id = ? ORDER BY r.next_due_date, r.id",
                ps -> ps.setInt(1, userId), JdbcRecurringDao::map));
    }

    @Override
    public List<RecurringTransaction> findDue(int userId, LocalDate today) {
        return tm.withConnection(c -> query(c,
                SELECT + "WHERE r.user_id = ? AND r.is_active = TRUE AND r.next_due_date <= ? "
                        + "ORDER BY r.next_due_date, r.id",
                ps -> {
                    ps.setInt(1, userId);
                    setDate(ps, 2, today);
                }, JdbcRecurringDao::map));
    }

    @Override
    public boolean updateNextDue(int userId, int id, LocalDate nextDue) {
        return tm.withConnection(c -> JdbcSupport.update(c,
                "UPDATE recurring_transactions SET next_due_date = ? WHERE user_id = ? AND id = ?",
                ps -> {
                    setDate(ps, 1, nextDue);
                    ps.setInt(2, userId);
                    ps.setInt(3, id);
                }) > 0);
    }

    @Override
    public boolean setActive(int userId, int id, boolean active) {
        return tm.withConnection(c -> JdbcSupport.update(c,
                "UPDATE recurring_transactions SET is_active = ? WHERE user_id = ? AND id = ?",
                ps -> {
                    ps.setBoolean(1, active);
                    ps.setInt(2, userId);
                    ps.setInt(3, id);
                }) > 0);
    }

    @Override
    public boolean delete(int userId, int id) {
        return tm.withConnection(c -> JdbcSupport.update(c,
                "DELETE FROM recurring_transactions WHERE user_id = ? AND id = ?",
                ps -> {
                    ps.setInt(1, userId);
                    ps.setInt(2, id);
                }) > 0);
    }

    private static RecurringTransaction map(ResultSet rs) throws SQLException {
        return new RecurringTransaction(rs.getInt("id"), rs.getInt("user_id"), rs.getInt("category_id"),
                rs.getString("category_name"), TransactionType.valueOf(rs.getString("type")),
                getMoney(rs, "amount"), rs.getString("description"),
                Frequency.valueOf(rs.getString("frequency")), getDate(rs, "anchor_date"),
                getDate(rs, "next_due_date"), rs.getBoolean("is_active"));
    }
}
