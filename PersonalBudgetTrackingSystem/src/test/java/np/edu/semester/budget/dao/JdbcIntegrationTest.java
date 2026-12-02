package np.edu.semester.budget.dao;

import np.edu.semester.budget.AppContext;
import np.edu.semester.budget.dao.jdbc.JdbcDaoFactory;
import np.edu.semester.budget.dao.jdbc.JdbcTransactionManager;
import np.edu.semester.budget.exception.AuthenticationException;
import np.edu.semester.budget.exception.DataAccessException;
import np.edu.semester.budget.exception.ValidationException;
import np.edu.semester.budget.model.BudgetStatus;
import np.edu.semester.budget.model.Category;
import np.edu.semester.budget.model.Frequency;
import np.edu.semester.budget.model.SavingsGoal;
import np.edu.semester.budget.model.Transaction;
import np.edu.semester.budget.model.TransactionFilter;
import np.edu.semester.budget.model.TransactionType;
import np.edu.semester.budget.model.User;
import np.edu.semester.budget.util.Database;
import np.edu.semester.budget.util.DbConfig;
import np.edu.semester.budget.util.PasswordUtil;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs the real SQL against a real MySQL 8 database. It is skipped unless these environment variables are set:
 * <pre>
 *   BUDGET_TEST_DB_URL       e.g. jdbc:mysql://localhost:3306/personal_budget_test?useSSL=false&amp;allowPublicKeyRetrieval=true
 *   BUDGET_TEST_DB_USER      e.g. root
 *   BUDGET_TEST_DB_PASSWORD
 * </pre>
 * The database must already contain the tables from database/schema.sql. Use a separate test database: every test
 * creates its own uniquely named users and deletes them (and their rows) afterwards.
 */
class JdbcIntegrationTest {

    private static final LocalDate TODAY = LocalDate.now();

    private static Database database() {
        String url = System.getenv("BUDGET_TEST_DB_URL");
        Assumptions.assumeTrue(url != null && !url.isBlank(), "BUDGET_TEST_DB_URL is not set - skipping MySQL tests");
        String user = System.getenv().getOrDefault("BUDGET_TEST_DB_USER", "root");
        String password = System.getenv().getOrDefault("BUDGET_TEST_DB_PASSWORD", "");
        return new Database(new DbConfig(url, user, password, 4));
    }

    private static String email() {
        return "it-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
    }

    /** Removes a user's rows in the order the foreign keys require. */
    private static void cleanup(Database db, int... userIds) throws Exception {
        try (var lease = db.pool().lease()) {
            Connection c = lease.connection();
            for (int id : userIds) {
                for (String table : new String[]{"transactions", "savings_contributions", "savings_goals", "budgets",
                        "recurring_transactions", "audit_log", "categories"}) {
                    try (PreparedStatement ps = c.prepareStatement("DELETE FROM " + table + " WHERE user_id = ?")) {
                        ps.setInt(1, id);
                        ps.executeUpdate();
                    }
                }
                try (PreparedStatement ps = c.prepareStatement("DELETE FROM users WHERE id = ?")) {
                    ps.setInt(1, id);
                    ps.executeUpdate();
                }
            }
        }
    }

    private static AppContext app(Database db) {
        JdbcTransactionManager tm = new JdbcTransactionManager(db.pool());
        return AppContext.of(JdbcDaoFactory.create(tm), tm, Clock.systemDefaultZone(), new PasswordUtil(1000));
    }

    private static Category cat(AppContext ctx, int userId, String name, TransactionType type) {
        return ctx.categories().list(userId, true).stream()
                .filter(c -> c.type() == type && c.name().equals(name)).findFirst().orElseThrow();
    }

    @Test
    void registerLoginLockoutAndIsolationOnMySql() throws Exception {
        Database db = database();
        AppContext ctx = app(db);
        String emailA = email();
        String emailB = email();
        User a = null;
        User b = null;
        try {
            char[] pw = "Passw0rd!".toCharArray();
            a = ctx.auth().register("Alice", emailA, pw.clone());
            b = ctx.auth().register("Bob", emailB, pw.clone());
            final int aid = a.id();
            final int bid = b.id();
            assertThrows(ValidationException.class, () -> ctx.auth().register("Alice 2", emailA.toUpperCase(), pw.clone()));
            assertEquals(aid, ctx.auth().login(emailA, pw.clone()).id());
            assertFalse(ctx.categories().list(aid, false).isEmpty(), "default categories are seeded");

            // transactions: ownership, CHECK constraint, injection text, LIKE escaping
            int food = cat(ctx, aid, "Food", TransactionType.EXPENSE).id();
            int salary = cat(ctx, aid, "Salary", TransactionType.INCOME).id();
            int id = ctx.transactions().add(aid, TransactionType.EXPENSE, food, new BigDecimal("100.50"), TODAY,
                    "100% 'quoted'; DROP TABLE users;--").id();
            ctx.transactions().add(aid, TransactionType.INCOME, salary, new BigDecimal("5000"), TODAY, "Pay");
            assertThrows(ValidationException.class, () -> ctx.transactions().find(bid, id));
            assertEquals(1, ctx.transactions().search(aid, new TransactionFilter(null, null, null, null, "100%", 0)).size());
            assertEquals(0, ctx.transactions().search(aid, new TransactionFilter(null, null, null, null, "%%%", 0)).size(),
                    "% in the search box is literal, not a wildcard");
            assertEquals(new BigDecimal("4899.50"), ctx.reports().summary(aid, null, null).balance());
            DaoSet daos = JdbcDaoFactory.create(new JdbcTransactionManager(db.pool()));
            assertThrows(DataAccessException.class, () -> daos.transactions().insert(new Transaction(0, aid, food, "Food",
                    TransactionType.EXPENSE, BigDecimal.ZERO, TODAY, "zero", null)), "DB CHECK (amount > 0)");

            // category rules enforced by the database as well as the service
            assertThrows(ValidationException.class, () -> ctx.categories().delete(aid, food));
            DataAccessException fk = assertThrows(DataAccessException.class, () -> daos.categories().delete(aid, food));
            assertFalse(fk.isDuplicate());
            assertThrows(DataAccessException.class, () -> daos.categories().insert(new Category(0, aid, "FOOD",
                    TransactionType.EXPENSE, false)), "unique (user, name, type), case-insensitive");

            // budgets: overall (NULL category) and per-category, one per month
            YearMonth month = YearMonth.from(TODAY);
            ctx.budgets().setBudget(aid, month, null, new BigDecimal("125"));
            ctx.budgets().setBudget(aid, month, null, new BigDecimal("120"));
            ctx.budgets().setBudget(aid, month, food, new BigDecimal("1000"));
            var usage = ctx.budgets().usageForMonth(aid, month);
            assertEquals(2, usage.size());
            assertEquals(new BigDecimal("120.00"), usage.get(0).budget().limit());
            assertEquals(BudgetStatus.WARNING, usage.get(0).status(), "100.50 of 120.00 = 83.75%");
            assertTrue(ctx.budgets().usageForMonth(bid, month).isEmpty());

            // reports
            assertEquals(1, ctx.reports().breakdown(aid, TransactionType.EXPENSE, null, null).size());
            assertEquals(6, ctx.reports().trend(aid, month, 6).size());
        } finally {
            cleanup(db, a == null ? 0 : a.id(), b == null ? 0 : b.id());
            db.close();
        }
    }

    @Test
    void lockoutAfterFiveWrongPasswordsOnMySql() throws Exception {
        Database db = database();
        AppContext ctx = app(db);
        String email = email();
        User u = null;
        try {
            u = ctx.auth().register("Lock Test", email, "Passw0rd!".toCharArray());
            for (int i = 0; i < 5; i++) {
                assertThrows(AuthenticationException.class, () -> ctx.auth().login(email, "Wrong1234!".toCharArray()));
            }
            AuthenticationException e = assertThrows(AuthenticationException.class,
                    () -> ctx.auth().login(email, "Passw0rd!".toCharArray()));
            assertTrue(e.getMessage().contains("locked"));
        } finally {
            cleanup(db, u == null ? 0 : u.id());
            db.close();
        }
    }

    @Test
    void contributionIsAtomicAndRollbackWorksOnMySql() throws Exception {
        Database db = database();
        AppContext ctx = app(db);
        JdbcTransactionManager tm = new JdbcTransactionManager(db.pool());
        DaoSet daos = JdbcDaoFactory.create(tm);
        User u = null;
        try {
            u = ctx.auth().register("Saver", email(), "Passw0rd!".toCharArray());
            final int uid = u.id();
            SavingsGoal goal = ctx.goals().create(uid, "Laptop", new BigDecimal("1000"), null);

            ctx.goals().contribute(uid, goal.id(), new BigDecimal("250.25"), TODAY, true);
            assertEquals(new BigDecimal("250.25"), ctx.goals().listProgress(uid).get(0).goal().current());
            assertEquals(1, ctx.goals().history(uid, goal.id()).size());
            var rows = ctx.transactions().search(uid, TransactionFilter.all());
            assertEquals(1, rows.size());
            assertTrue(rows.get(0).isGoalLinked());
            assertThrows(ValidationException.class, () -> ctx.transactions().delete(uid, rows.get(0).id()));

            // a failure inside a unit of work leaves nothing behind
            assertThrows(IllegalStateException.class, () -> tm.run(() -> {
                daos.categories().insert(new Category(0, uid, "Rolled back", TransactionType.EXPENSE, false));
                daos.goals().updateCurrentAmount(uid, goal.id(), new BigDecimal("999.00"));
                throw new IllegalStateException("simulated failure");
            }));
            assertTrue(daos.categories().findByNameAndType(uid, "Rolled back", TransactionType.EXPENSE).isEmpty());
            assertEquals(new BigDecimal("250.25"), daos.goals().findById(uid, goal.id()).orElseThrow().current());

            // deleting the goal cascades its contributions and keeps (but unlinks) the expense
            ctx.goals().delete(uid, goal.id());
            var after = ctx.transactions().search(uid, TransactionFilter.all());
            assertEquals(1, after.size());
            assertFalse(after.get(0).isGoalLinked());
        } finally {
            cleanup(db, u == null ? 0 : u.id());
            db.close();
        }
    }

    @Test
    void recurringCatchUpOnMySql() throws Exception {
        Database db = database();
        AppContext ctx = app(db);
        User u = null;
        try {
            u = ctx.auth().register("Rent Test", email(), "Passw0rd!".toCharArray());
            int rent = cat(ctx, u.id(), "Rent", TransactionType.EXPENSE).id();
            ctx.recurring().create(u.id(), TransactionType.EXPENSE, rent, new BigDecimal("12000"), "Rent",
                    Frequency.MONTHLY, TODAY.minusMonths(2));
            assertEquals(3, ctx.recurring().processDue(u.id()));
            assertEquals(0, ctx.recurring().processDue(u.id()));
            assertEquals(3, ctx.transactions().search(u.id(), TransactionFilter.all()).size());
        } finally {
            cleanup(db, u == null ? 0 : u.id());
            db.close();
        }
    }
}
