package np.edu.semester.budget.model;

import java.math.BigDecimal;

public record Summary(BigDecimal income, BigDecimal expense) {
    public BigDecimal balance() {
        return income.subtract(expense);
    }
}
