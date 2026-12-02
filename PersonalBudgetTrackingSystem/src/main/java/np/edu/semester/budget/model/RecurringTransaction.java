package np.edu.semester.budget.model;

import java.math.BigDecimal;
import java.time.LocalDate;

public record RecurringTransaction(int id, int userId, int categoryId, String categoryName, TransactionType type,
                                   BigDecimal amount, String description, Frequency frequency,
                                   LocalDate anchorDate, LocalDate nextDueDate, boolean active) {
}
