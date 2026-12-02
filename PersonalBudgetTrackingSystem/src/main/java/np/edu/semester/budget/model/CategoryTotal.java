package np.edu.semester.budget.model;

import java.math.BigDecimal;

public record CategoryTotal(int categoryId, String name, BigDecimal total) {
}
