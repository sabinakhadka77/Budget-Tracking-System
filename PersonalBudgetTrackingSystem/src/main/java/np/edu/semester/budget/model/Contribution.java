package np.edu.semester.budget.model;

import java.math.BigDecimal;
import java.time.LocalDate;

public record Contribution(int id, int goalId, int userId, BigDecimal amount, LocalDate date) {
}
