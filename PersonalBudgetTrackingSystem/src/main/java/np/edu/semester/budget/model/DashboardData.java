package np.edu.semester.budget.model;

import java.time.YearMonth;
import java.util.List;

public record DashboardData(YearMonth month, Summary allTime, Summary thisMonth, List<BudgetUsage> budgets,
                            List<Transaction> recent, List<CategoryTotal> expenseBreakdown,
                            List<MonthlyTotal> trend) {
}
