package np.edu.semester.budget.model;

import java.math.BigDecimal;
import java.time.LocalDate;

public record SavingsGoal(int id, int userId, String title, BigDecimal target, BigDecimal current,
                          LocalDate targetDate) {
}
