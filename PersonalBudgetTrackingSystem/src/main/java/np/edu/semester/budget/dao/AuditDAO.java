package np.edu.semester.budget.dao;

import np.edu.semester.budget.model.AuditEntry;

import java.util.List;

public interface AuditDAO {

    void insert(AuditEntry entry);

    /** Newest first. */
    List<AuditEntry> findRecent(int userId, int limit);
}
