package np.edu.semester.budget.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/** A monthly spending limit. {@code categoryId == null} means the overall budget for the month. */
public record Budget(int id, int userId, LocalDate month, Integer categoryId, String categoryName,
                     BigDecimal limit) {
}
