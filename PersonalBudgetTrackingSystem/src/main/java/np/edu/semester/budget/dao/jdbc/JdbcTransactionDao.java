package np.edu.semester.budget.dao.jdbc;

import np.edu.semester.budget.dao.TransactionDAO;
import np.edu.semester.budget.model.CategoryTotal;
import np.edu.semester.budget.model.MonthlyTotal;
import np.edu.semester.budget.model.Transaction;
import np.edu.semester.budget.model.TransactionFilter;
import np.edu.semester.budget.model.TransactionType;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import static np.edu.semester.budget.dao.jdbc.JdbcSupport.*;

public final class JdbcTransactionDao implements TransactionDAO {

    /** The category join also checks c.user_id so a row can never pair with another user's category. */
    private static final String SELECT =
            "SELECT t.id, t.user_id, t.category_id, c.name AS category_name, t.type, t.amount, "
                    + "t.transaction_date, t.description, t.contribution_id "
                    + "FROM transactions t JOIN categories c ON c.id = t.category_id AND c.user_id = t.user_id ";

    private final JdbcTransactionManager tm;

    public JdbcTransactionDao(JdbcTransactionManager tm) {
        this.tm = tm;
    }

    @Override
    public int insert(Transaction t) {
        return tm.withConnection(c -> JdbcSupport.insert(c,
                "INSERT INTO transactions (user_id, category_id, type, amount, transaction_date, description, "
                        + "contribution_id) VALUES (?, ?, ?, ?, ?, ?, ?)",
                ps -> {
                    ps.setInt(1, t.userId());
                    ps.setInt(2, t.categoryId());
                    ps.setString(3, t.type().name());
                    ps.setBigDecimal(4, t.amount());
                    setDate(ps, 5, t.date());
                    ps.setString(6, t.description());
                    setInt(ps, 7, t.contributionId());
                }));
    }

    @Override
    public boolean update(Transaction t) {
        return tm.withConnection(c -> JdbcSupport.update(c,
                "UPDATE transactions SET category_id = ?, type = ?, amount = ?, transaction_date = ?, "
                        + "description = ? WHERE id = ? AND user_id = ?",
                ps -> {
                    ps.setInt(1, t.categoryId());
                    ps.setString(2, t.type().name());
                    ps.setBigDecimal(3, t.amount());
                    setDate(ps, 4, t.date());
                    ps.setString(5, t.description());
                    ps.setInt(6, t.id());
                    ps.setInt(7, t.userId());
                }) > 0);
    }

    @Override
    public boolean delete(int userId, int id) {
        return tm.withConnection(c -> JdbcSupport.update(c,
                "DELETE FROM transactions WHERE id = ? AND user_id = ?",
                ps -> {
                    ps.setInt(1, id);
                    ps.setInt(2, userId);
                }) > 0);
    }

    @Override
    public Optional<Transaction> findById(int userId, int id) {
        return tm.withConnection(c -> queryOne(c, SELECT + "WHERE t.user_id = ? AND t.id = ?",
                ps -> {
                    ps.setInt(1, userId);
                    ps.setInt(2, id);
                }, JdbcTransactionDao::map));
    }

    @Override
    public List<Transaction> search(int userId, TransactionFilter f) {
        StringBuilder sql = new StringBuilder(SELECT).append("WHERE t.user_id = ?");
        // Parameters are bound in the same order the clauses are appended.
        List<Object> params = new ArrayList<>();
        appendDates(sql, params, "t.transaction_date", f.from(), f.to());
        if (f.type() != null) {
            sql.append(" AND t.type = ?");
            params.add(f.type().name());
        }
        if (f.categoryId() != null) {
            sql.append(" AND t.category_id = ?");
            params.add(f.categoryId());
        }
        if (f.text() != null && !f.text().isBlank()) {
            sql.append(" AND (t.description LIKE ? OR c.name LIKE ?)");
            String pattern = likePattern(f.text().trim());
            params.add(pattern);
            params.add(pattern);
        }
        sql.append(" ORDER BY t.transaction_date DESC, t.id DESC");
        if (f.limit() > 0) {
            sql.append(" LIMIT ").append(f.limit());   // an int, never user text
        }
        return tm.withConnection(c -> query(c, sql.toString(), ps -> {
            ps.setInt(1, userId);
            bindAll(ps, 2, params);
        }, JdbcTransactionDao::map));
    }

    @Override
    public BigDecimal sum(int userId, TransactionType type, LocalDate from, LocalDate to) {
        StringBuilder sql = new StringBuilder(
                "SELECT COALESCE(SUM(amount), 0) AS total FROM transactions WHERE user_id = ? AND type = ?");
        List<Object> params = new ArrayList<>();
        appendDates(sql, params, "transaction_date", from, to);
        return tm.withConnection(c -> queryOne(c, sql.toString(), ps -> {
            ps.setInt(1, userId);
            ps.setString(2, type.name());
            bindAll(ps, 3, params);
        }, rs -> getMoney(rs, "total")).orElse(BigDecimal.ZERO.setScale(2)));
    }

    @Override
    public List<CategoryTotal> totalsByCategory(int userId, TransactionType type, LocalDate from, LocalDate to) {
        StringBuilder sql = new StringBuilder(
                "SELECT c.id AS category_id, c.name AS category_name, SUM(t.amount) AS total "
                        + "FROM transactions t JOIN categories c ON c.id = t.category_id AND c.user_id = t.user_id "
                        + "WHERE t.user_id = ? AND t.type = ?");
        List<Object> params = new ArrayList<>();
        appendDates(sql, params, "t.transaction_date", from, to);
        sql.append(" GROUP BY c.id, c.name ORDER BY total DESC, c.name");
        return tm.withConnection(c -> query(c, sql.toString(), ps -> {
            ps.setInt(1, userId);
            ps.setString(2, type.name());
            bindAll(ps, 3, params);
        }, rs -> new CategoryTotal(rs.getInt("category_id"), rs.getString("category_name"),
                getMoney(rs, "total"))));
    }

    @Override
    public List<MonthlyTotal> monthlyTotals(int userId, LocalDate from, LocalDate to) {
        StringBuilder sql = new StringBuilder(
                "SELECT DATE_FORMAT(transaction_date, '%Y-%m') AS ym, type, SUM(amount) AS total "
                        + "FROM transactions WHERE user_id = ?");
        List<Object> params = new ArrayList<>();
        appendDates(sql, params, "transaction_date", from, to);
        sql.append(" GROUP BY ym, type ORDER BY ym");

        record Row(YearMonth month, String type, BigDecimal total) {
        }
        List<Row> rows = tm.withConnection(c -> query(c, sql.toString(), ps -> {
            ps.setInt(1, userId);
            bindAll(ps, 2, params);
        }, rs -> new Row(YearMonth.parse(rs.getString("ym")), rs.getString("type"), getMoney(rs, "total"))));

        Map<YearMonth, BigDecimal[]> byMonth = new TreeMap<>();
        for (Row r : rows) {
            BigDecimal[] pair = byMonth.computeIfAbsent(r.month(),
                    k -> new BigDecimal[]{BigDecimal.ZERO.setScale(2), BigDecimal.ZERO.setScale(2)});
            pair[TransactionType.INCOME.name().equals(r.type()) ? 0 : 1] = r.total();
        }
        List<MonthlyTotal> out = new ArrayList<>();
        byMonth.forEach((m, pair) -> out.add(new MonthlyTotal(m, pair[0], pair[1])));
        return out;
    }

    private static void appendDates(StringBuilder sql, List<Object> params, String column, LocalDate from,
                                    LocalDate to) {
        if (from != null) {
            sql.append(" AND ").append(column).append(" >= ?");
            params.add(from);
        }
        if (to != null) {
            sql.append(" AND ").append(column).append(" <= ?");
            params.add(to);
        }
    }

    private static void bindAll(java.sql.PreparedStatement ps, int startIndex, List<Object> params)
            throws SQLException {
        int i = startIndex;
        for (Object p : params) {
            ps.setObject(i++, p);
        }
    }

    private static Transaction map(ResultSet rs) throws SQLException {
        return new Transaction(rs.getInt("id"), rs.getInt("user_id"), rs.getInt("category_id"),
                rs.getString("category_name"), TransactionType.valueOf(rs.getString("type")),
                getMoney(rs, "amount"), getDate(rs, "transaction_date"), rs.getString("description"),
                getInteger(rs, "contribution_id"));
    }
}
