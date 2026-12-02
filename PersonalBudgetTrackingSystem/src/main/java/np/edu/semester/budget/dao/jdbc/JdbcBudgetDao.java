package np.edu.semester.budget.dao.jdbc;

import np.edu.semester.budget.dao.BudgetDAO;
import np.edu.semester.budget.model.Budget;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static np.edu.semester.budget.dao.jdbc.JdbcSupport.*;

public final class JdbcBudgetDao implements BudgetDAO {

    private final JdbcTransactionManager tm;

    public JdbcBudgetDao(JdbcTransactionManager tm) {
        this.tm = tm;
    }

    @Override
    public void save(int userId, LocalDate month, Integer categoryId, BigDecimal limit) {
        tm.withConnection(c -> {
            // "<=>" is MySQL's NULL-safe equality, so categoryId == null matches the overall budget row.
            Optional<Integer> existing = queryOne(c,
                    "SELECT id FROM budgets WHERE user_id = ? AND budget_month = ? AND category_id <=> ?",
                    ps -> {
                        ps.setInt(1, userId);
                        setDate(ps, 2, month);
                        setInt(ps, 3, categoryId);
                    }, rs -> rs.getInt("id"));
            if (existing.isPresent()) {
                JdbcSupport.update(c, "UPDATE budgets SET limit_amount = ? WHERE id = ? AND user_id = ?", ps -> {
                    ps.setBigDecimal(1, limit);
                    ps.setInt(2, existing.get());
                    ps.setInt(3, userId);
                });
            } else {
                JdbcSupport.insert(c,
                        "INSERT INTO budgets (user_id, budget_month, category_id, limit_amount) VALUES (?, ?, ?, ?)",
                        ps -> {
                            ps.setInt(1, userId);
                            setDate(ps, 2, month);
                            setInt(ps, 3, categoryId);
                            ps.setBigDecimal(4, limit);
                        });
            }
            return null;
        });
    }

    @Override
    public List<Budget> findForMonth(int userId, LocalDate month) {
        return tm.withConnection(c -> query(c,
                "SELECT b.id, b.user_id, b.budget_month, b.category_id, c.name AS category_name, b.limit_amount "
                        + "FROM budgets b LEFT JOIN categories c ON c.id = b.category_id AND c.user_id = b.user_id "
                        + "WHERE b.user_id = ? AND b.budget_month = ? "
                        + "ORDER BY (b.category_id IS NOT NULL), c.name",
                ps -> {
                    ps.setInt(1, userId);
                    setDate(ps, 2, month);
                },
                rs -> new Budget(rs.getInt("id"), rs.getInt("user_id"), getDate(rs, "budget_month"),
                        getInteger(rs, "category_id"), rs.getString("category_name"),
                        getMoney(rs, "limit_amount"))));
    }

    @Override
    public boolean delete(int userId, int id) {
        return tm.withConnection(c -> JdbcSupport.update(c,
                "DELETE FROM budgets WHERE id = ? AND user_id = ?",
                ps -> {
                    ps.setInt(1, id);
                    ps.setInt(2, userId);
                }) > 0);
    }
}
