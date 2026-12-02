package np.edu.semester.budget.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One income or expense entry. {@code contributionId} is set only for the expense that a
 * savings-goal contribution creates; such entries are managed by the savings goal.
 */
public record Transaction(int id, int userId, int categoryId, String categoryName, TransactionType type,
                          BigDecimal amount, LocalDate date, String description, Integer contributionId) {

    public boolean isGoalLinked() {
        return contributionId != null;
    }
}
