package np.edu.semester.budget.service;

import np.edu.semester.budget.dao.AuditDAO;
import np.edu.semester.budget.model.AuditEntry;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Cross-cutting record of who changed what. Other services call {@link #record} inside the same database
 * transaction as the change itself, so the log can never disagree with the data.
 */
public final class AuditService {

    private final AuditDAO dao;
    private final Clock clock;

    public AuditService(AuditDAO dao, Clock clock) {
        this.dao = dao;
        this.clock = clock;
    }

    public void record(int userId, String action, String entity, Integer entityId, String details) {
        String text = details == null ? null : (details.length() > 250 ? details.substring(0, 250) : details);
        dao.insert(new AuditEntry(0, userId, action, entity, entityId, text, LocalDateTime.now(clock)));
    }

    public List<AuditEntry> recent(int userId, int limit) {
        return dao.findRecent(userId, limit);
    }
}
