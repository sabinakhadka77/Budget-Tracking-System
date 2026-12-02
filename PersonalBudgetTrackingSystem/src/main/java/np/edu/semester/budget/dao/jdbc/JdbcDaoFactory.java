package np.edu.semester.budget.dao.jdbc;

import np.edu.semester.budget.dao.DaoSet;

/** Builds the full set of JDBC DAOs that share one transaction manager. */
public final class JdbcDaoFactory {

    private JdbcDaoFactory() {
    }

    public static DaoSet create(JdbcTransactionManager tm) {
        return new DaoSet(new JdbcUserDao(tm), new JdbcCategoryDao(tm), new JdbcTransactionDao(tm),
                new JdbcBudgetDao(tm), new JdbcSavingsGoalDao(tm), new JdbcContributionDao(tm),
                new JdbcRecurringDao(tm), new JdbcAuditDao(tm));
    }
}
