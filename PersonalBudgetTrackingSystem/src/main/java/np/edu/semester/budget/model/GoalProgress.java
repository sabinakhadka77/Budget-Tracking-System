package np.edu.semester.budget.model;

import java.math.BigDecimal;

public record GoalProgress(SavingsGoal goal, BigDecimal percent, BigDecimal remaining, boolean completed) {
}
