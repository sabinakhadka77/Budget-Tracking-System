package np.edu.semester.budget.dao.jdbc;

import np.edu.semester.budget.dao.CategoryDAO;
import np.edu.semester.budget.model.Category;
import np.edu.semester.budget.model.TransactionType;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import static np.edu.semester.budget.dao.jdbc.JdbcSupport.*;

public final class JdbcCategoryDao implements CategoryDAO {

    private static final String SELECT = "SELECT id, user_id, name, type, is_archived FROM categories ";

    private final JdbcTransactionManager tm;

    public JdbcCategoryDao(JdbcTransactionManager tm) {
        this.tm = tm;
    }

    @Override
    public int insert(Category cat) {
        return tm.withConnection(c -> JdbcSupport.insert(c,
                "INSERT INTO categories (user_id, name, type, is_archived) VALUES (?, ?, ?, ?)",
                ps -> {
                    ps.setInt(1, cat.userId());
                    ps.setString(2, cat.name());
                    ps.setString(3, cat.type().name());
                    ps.setBoolean(4, cat.archived());
                }));
    }

    @Override
    public Optional<Category> findById(int userId, int id) {
        return tm.withConnection(c -> queryOne(c, SELECT + "WHERE user_id = ? AND id = ?",
                ps -> {
                    ps.setInt(1, userId);
                    ps.setInt(2, id);
                }, JdbcCategoryDao::map));
    }

    @Override
    public Optional<Category> findByNameAndType(int userId, String name, TransactionType type) {
        return tm.withConnection(c -> queryOne(c, SELECT + "WHERE user_id = ? AND name = ? AND type = ?",
                ps -> {
                    ps.setInt(1, userId);
                    ps.setString(2, name);
                    ps.setString(3, type.name());
                }, JdbcCategoryDao::map));
    }

    @Override
    public List<Category> findAll(int userId, boolean includeArchived) {
        String sql = SELECT + "WHERE user_id = ?" + (includeArchived ? "" : " AND is_archived = FALSE")
                + " ORDER BY type, name";
        return tm.withConnection(c -> query(c, sql, ps -> ps.setInt(1, userId), JdbcCategoryDao::map));
    }

    @Override
    public boolean update(int userId, int id, String name, boolean archived) {
        return tm.withConnection(c -> JdbcSupport.update(c,
                "UPDATE categories SET name = ?, is_archived = ? WHERE user_id = ? AND id = ?",
                ps -> {
                    ps.setString(1, name);
                    ps.setBoolean(2, archived);
                    ps.setInt(3, userId);
                    ps.setInt(4, id);
                }) > 0);
    }

    @Override
    public boolean delete(int userId, int id) {
        return tm.withConnection(c -> JdbcSupport.update(c,
                "DELETE FROM categories WHERE user_id = ? AND id = ?",
                ps -> {
                    ps.setInt(1, userId);
                    ps.setInt(2, id);
                }) > 0);
    }

    @Override
    public int countUsage(int userId, int id) {
        String sql = "SELECT (SELECT COUNT(*) FROM transactions WHERE user_id = ? AND category_id = ?)"
                + " + (SELECT COUNT(*) FROM recurring_transactions WHERE user_id = ? AND category_id = ?)"
                + " + (SELECT COUNT(*) FROM budgets WHERE user_id = ? AND category_id = ?) AS n";
        return tm.withConnection(c -> queryOne(c, sql, ps -> {
            for (int i = 0; i < 3; i++) {
                ps.setInt(i * 2 + 1, userId);
                ps.setInt(i * 2 + 2, id);
            }
        }, rs -> rs.getInt("n")).orElse(0));
    }

    @Override
    public void reassign(int userId, int fromId, int toId) {
        tm.withConnection(c -> {
            Binder move = ps -> {
                ps.setInt(1, toId);
                ps.setInt(2, userId);
                ps.setInt(3, fromId);
            };
            JdbcSupport.update(c, "UPDATE transactions SET category_id = ? WHERE user_id = ? AND category_id = ?", move);
            JdbcSupport.update(c, "UPDATE recurring_transactions SET category_id = ? WHERE user_id = ? AND category_id = ?", move);
            JdbcSupport.update(c, "DELETE FROM budgets WHERE user_id = ? AND category_id = ?", ps -> {
                ps.setInt(1, userId);
                ps.setInt(2, fromId);
            });
            return null;
        });
    }

    private static Category map(ResultSet rs) throws SQLException {
        return new Category(rs.getInt("id"), rs.getInt("user_id"), rs.getString("name"),
                TransactionType.valueOf(rs.getString("type")), rs.getBoolean("is_archived"));
    }
}
