package np.edu.semester.budget;

import np.edu.semester.budget.dao.DaoSet;
import np.edu.semester.budget.dao.TransactionRunner;
import np.edu.semester.budget.dao.jdbc.JdbcDaoFactory;
import np.edu.semester.budget.dao.jdbc.JdbcTransactionManager;
import np.edu.semester.budget.service.AuditService;
import np.edu.semester.budget.service.AuthService;
import np.edu.semester.budget.service.BudgetService;
import np.edu.semester.budget.service.CategoryService;
import np.edu.semester.budget.service.RecurringService;
import np.edu.semester.budget.service.ReportService;
import np.edu.semester.budget.service.SavingsGoalService;
import np.edu.semester.budget.service.TransactionService;
import np.edu.semester.budget.util.Database;
import np.edu.semester.budget.util.PasswordUtil;
import np.edu.semester.budget.util.SessionContext;

import java.time.Clock;

/**
 * Composition root: builds every service from a set of DAOs and hands them to the UI.
 * The UI never sees a DAO or a Connection. Dependencies are passed in through constructors (no static
 * singletons), so tests can build the same object graph on top of in-memory DAOs.
 */
public final class AppContext implements AutoCloseable {

    private final SessionContext session;
    private final AuditService audit;
    private final CategoryService categories;
    private final BudgetService budgets;
    private final TransactionService transactions;
    private final SavingsGoalService goals;
    private final RecurringService recurring;
    private final ReportService reports;
    private final AuthService auth;
    private final Clock clock;
    private final Database database;

    private AppContext(DaoSet daos, TransactionRunner tx, Clock clock, PasswordUtil passwords, Database database) {
        this.clock = clock;
        this.database = database;
        this.session = new SessionContext(clock);
        this.audit = new AuditService(daos.audit(), clock);
        this.categories = new CategoryService(daos.categories(), tx, audit);
        this.budgets = new BudgetService(daos.budgets(), daos.transactions(), categories, audit, tx);
        this.transactions = new TransactionService(daos.transactions(), categories, budgets, audit, tx, clock);
        this.goals = new SavingsGoalService(daos.goals(), daos.contributions(), daos.transactions(), categories,
                audit, tx, clock);
        this.recurring = new RecurringService(daos.recurring(), daos.transactions(), categories, audit, tx, clock);
        this.reports = new ReportService(daos.transactions(), budgets, clock);
        this.auth = new AuthService(daos.users(), categories, passwords, audit, tx, clock);
    }

    /** Production wiring: MySQL through JDBC. */
    public static AppContext jdbc(Database database) {
        JdbcTransactionManager tm = new JdbcTransactionManager(database.pool());
        return new AppContext(JdbcDaoFactory.create(tm), tm, Clock.systemDefaultZone(), new PasswordUtil(),
                database);
    }

    /** Custom wiring, used by tests with in-memory DAOs, a fixed clock and a cheap password hash. */
    public static AppContext of(DaoSet daos, TransactionRunner tx, Clock clock, PasswordUtil passwords) {
        return new AppContext(daos, tx, clock, passwords, null);
    }

    public SessionContext session() { return session; }
    public AuthService auth() { return auth; }
    public CategoryService categories() { return categories; }
    public TransactionService transactions() { return transactions; }
    public BudgetService budgets() { return budgets; }
    public SavingsGoalService goals() { return goals; }
    public RecurringService recurring() { return recurring; }
    public ReportService reports() { return reports; }
    public AuditService audit() { return audit; }
    public Clock clock() { return clock; }

    @Override
    public void close() {
        if (database != null) {
            database.close();
        }
    }
}
