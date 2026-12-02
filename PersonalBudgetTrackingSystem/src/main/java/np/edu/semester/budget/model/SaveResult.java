package np.edu.semester.budget.model;

import java.util.List;

/** Result of saving a transaction: its id plus any budget alerts the new figures trigger. */
public record SaveResult(int id, List<BudgetUsage> alerts) {
}
