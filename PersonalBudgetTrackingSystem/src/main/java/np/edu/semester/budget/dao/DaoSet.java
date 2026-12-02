package np.edu.semester.budget.dao;

/** All DAOs of one storage implementation (JDBC in production, in-memory in tests). */
public record DaoSet(UserDAO users, CategoryDAO categories, TransactionDAO transactions, BudgetDAO budgets,
                     SavingsGoalDAO goals, ContributionDAO contributions, RecurringDAO recurring,
                     AuditDAO audit) {
}
