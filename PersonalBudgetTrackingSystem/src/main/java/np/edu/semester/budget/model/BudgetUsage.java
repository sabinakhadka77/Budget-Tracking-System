package np.edu.semester.budget.model;

import java.math.BigDecimal;

/** A budget together with how much of it has been spent and the resulting alert status. */
public record BudgetUsage(Budget budget, BigDecimal spent, BigDecimal percent, BudgetStatus status) {

    public String label() {
        return budget.categoryName() == null ? "Overall (excluding savings)" : budget.categoryName();
    }

    public BigDecimal remaining() {
        return budget.limit().subtract(spent);
    }
}
