package np.edu.semester.budget.dao.jdbc;

import np.edu.semester.budget.dao.AuditDAO;
import np.edu.semester.budget.model.AuditEntry;

import java.util.List;

import static np.edu.semester.budget.dao.jdbc.JdbcSupport.*;

public final class JdbcAuditDao implements AuditDAO {

    private final JdbcTransactionManager tm;

    public JdbcAuditDao(JdbcTransactionManager tm) {
        this.tm = tm;
    }

    @Override
    public void insert(AuditEntry e) {
        tm.withConnection(c -> JdbcSupport.insert(c,
                "INSERT INTO audit_log (user_id, action, entity, entity_id, details, created_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                ps -> {
                    ps.setInt(1, e.userId());
                    ps.setString(2, e.action());
                    ps.setString(3, e.entity());
                    setInt(ps, 4, e.entityId());
                    ps.setString(5, e.details());
                    setDateTime(ps, 6, e.createdAt());
                }));
    }

    @Override
    public List<AuditEntry> findRecent(int userId, int limit) {
        int capped = Math.max(1, Math.min(limit, 500));
        return tm.withConnection(c -> query(c,
                "SELECT id, user_id, action, entity, entity_id, details, created_at FROM audit_log "
                        + "WHERE user_id = ? ORDER BY created_at DESC, id DESC LIMIT " + capped,
                ps -> ps.setInt(1, userId),
                rs -> new AuditEntry(rs.getLong("id"), rs.getInt("user_id"), rs.getString("action"),
                        rs.getString("entity"), getInteger(rs, "entity_id"), rs.getString("details"),
                        getDateTime(rs, "created_at"))));
    }
}
