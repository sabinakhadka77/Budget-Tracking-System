package np.edu.semester.budget.dao.jdbc;

import np.edu.semester.budget.dao.ContributionDAO;
import np.edu.semester.budget.model.Contribution;

import java.util.List;

import static np.edu.semester.budget.dao.jdbc.JdbcSupport.*;

public final class JdbcContributionDao implements ContributionDAO {

    private final JdbcTransactionManager tm;

    public JdbcContributionDao(JdbcTransactionManager tm) {
        this.tm = tm;
    }

    @Override
    public int insert(Contribution k) {
        return tm.withConnection(c -> JdbcSupport.insert(c,
                "INSERT INTO savings_contributions (goal_id, user_id, amount, contribution_date) VALUES (?, ?, ?, ?)",
                ps -> {
                    ps.setInt(1, k.goalId());
                    ps.setInt(2, k.userId());
                    ps.setBigDecimal(3, k.amount());
                    setDate(ps, 4, k.date());
                }));
    }

    @Override
    public List<Contribution> findByGoal(int userId, int goalId) {
        return tm.withConnection(c -> query(c,
                "SELECT id, goal_id, user_id, amount, contribution_date FROM savings_contributions "
                        + "WHERE user_id = ? AND goal_id = ? ORDER BY contribution_date DESC, id DESC",
                ps -> {
                    ps.setInt(1, userId);
                    ps.setInt(2, goalId);
                },
                rs -> new Contribution(rs.getInt("id"), rs.getInt("goal_id"), rs.getInt("user_id"),
                        getMoney(rs, "amount"), getDate(rs, "contribution_date"))));
    }
}
