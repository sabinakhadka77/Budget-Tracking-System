package np.edu.semester.budget.dao.jdbc;

import np.edu.semester.budget.dao.SavingsGoalDAO;
import np.edu.semester.budget.model.SavingsGoal;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static np.edu.semester.budget.dao.jdbc.JdbcSupport.*;

public final class JdbcSavingsGoalDao implements SavingsGoalDAO {

    private static final String SELECT =
            "SELECT id, user_id, title, target_amount, current_amount, target_date FROM savings_goals ";

    private final JdbcTransactionManager tm;

    public JdbcSavingsGoalDao(JdbcTransactionManager tm) {
        this.tm = tm;
    }

    @Override
    public int insert(SavingsGoal g) {
        return tm.withConnection(c -> JdbcSupport.insert(c,
                "INSERT INTO savings_goals (user_id, title, target_amount, current_amount, target_date) "
                        + "VALUES (?, ?, ?, ?, ?)",
                ps -> {
                    ps.setInt(1, g.userId());
                    ps.setString(2, g.title());
                    ps.setBigDecimal(3, g.target());
                    ps.setBigDecimal(4, g.current());
                    setDate(ps, 5, g.targetDate());
                }));
    }

    @Override
    public List<SavingsGoal> findAll(int userId) {
        return tm.withConnection(c -> query(c, SELECT + "WHERE user_id = ? ORDER BY title",
                ps -> ps.setInt(1, userId), JdbcSavingsGoalDao::map));
    }

    @Override
    public Optional<SavingsGoal> findById(int userId, int id) {
        return tm.withConnection(c -> queryOne(c, SELECT + "WHERE user_id = ? AND id = ?",
                ps -> {
                    ps.setInt(1, userId);
                    ps.setInt(2, id);
                }, JdbcSavingsGoalDao::map));
    }

    @Override
    public Optional<SavingsGoal> findByIdForUpdate(int userId, int id) {
        return tm.withConnection(c -> queryOne(c, SELECT + "WHERE user_id = ? AND id = ? FOR UPDATE",
                ps -> {
                    ps.setInt(1, userId);
                    ps.setInt(2, id);
                }, JdbcSavingsGoalDao::map));
    }

    @Override
    public boolean update(int userId, int id, String title, BigDecimal target, LocalDate targetDate) {
        return tm.withConnection(c -> JdbcSupport.update(c,
                "UPDATE savings_goals SET title = ?, target_amount = ?, target_date = ? "
                        + "WHERE user_id = ? AND id = ?",
                ps -> {
                    ps.setString(1, title);
                    ps.setBigDecimal(2, target);
                    setDate(ps, 3, targetDate);
                    ps.setInt(4, userId);
                    ps.setInt(5, id);
                }) > 0);
    }

    @Override
    public boolean updateCurrentAmount(int userId, int id, BigDecimal newAmount) {
        return tm.withConnection(c -> JdbcSupport.update(c,
                "UPDATE savings_goals SET current_amount = ? WHERE user_id = ? AND id = ?",
                ps -> {
                    ps.setBigDecimal(1, newAmount);
                    ps.setInt(2, userId);
                    ps.setInt(3, id);
                }) > 0);
    }

    @Override
    public boolean delete(int userId, int id) {
        return tm.withConnection(c -> JdbcSupport.update(c,
                "DELETE FROM savings_goals WHERE user_id = ? AND id = ?",
                ps -> {
                    ps.setInt(1, userId);
                    ps.setInt(2, id);
                }) > 0);
    }

    private static SavingsGoal map(ResultSet rs) throws SQLException {
        return new SavingsGoal(rs.getInt("id"), rs.getInt("user_id"), rs.getString("title"),
                getMoney(rs, "target_amount"), getMoney(rs, "current_amount"), getDate(rs, "target_date"));
    }
}
