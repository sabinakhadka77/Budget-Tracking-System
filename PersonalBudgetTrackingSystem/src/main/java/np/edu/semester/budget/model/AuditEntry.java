package np.edu.semester.budget.model;

import java.time.LocalDateTime;

public record AuditEntry(long id, int userId, String action, String entity, Integer entityId, String details,
                         LocalDateTime createdAt) {
}
