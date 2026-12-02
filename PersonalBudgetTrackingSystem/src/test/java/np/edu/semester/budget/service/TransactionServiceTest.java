package np.edu.semester.budget.service;

import np.edu.semester.budget.exception.ValidationException;
import np.edu.semester.budget.model.BudgetStatus;
import np.edu.semester.budget.model.Summary;
import np.edu.semester.budget.model.Transaction;
import np.edu.semester.budget.model.TransactionFilter;
import np.edu.semester.budget.model.TransactionType;
import np.edu.semester.budget.model.User;
import np.edu.semester.budget.support.TestEnv;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransactionServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 1);
    private TestEnv env;
    private User user;
    private int food;
    private int salary;

    @BeforeEach
    void setUp() {
        env = new TestEnv();
        user = env.register("a@example.com");
        food = env.category(user.id(), "Food", TransactionType.EXPENSE).id();
        salary = env.category(user.id(), "Salary", TransactionType.INCOME).id();
    }

    private void addExpense(String amount) {
        env.ctx.transactions().add(user.id(), TransactionType.EXPENSE, food, new BigDecimal(amount), TODAY, "");
    }

    @Test
    void balanceFollowsIncomeAndExpense() {
        env.ctx.transactions().add(user.id(), TransactionType.INCOME, salary, new BigDecimal("5000"), TODAY, "Pay");
        addExpense("1500");
        Summary s = env.ctx.reports().summary(user.id(), null, null);
        assertEquals(TestEnv.money("5000"), s.income());
        assertEquals(TestEnv.money("1500"), s.expense());
        assertEquals(TestEnv.money("3500"), s.balance());
    }

    @Test
    void zeroNegativeAndHugeAmountsAreRejected() {
        for (String bad : new String[]{"0", "-10", "0.001", "99999999999.00"}) {
            assertThrows(ValidationException.class, () -> addExpense(bad), "should reject " + bad);
        }
        assertEquals(0, env.store.transactionCount());
    }

    @Test
    void invalidDatesAreRejected() {
        assertThrows(ValidationException.class, () -> env.ctx.transactions().add(user.id(), TransactionType.EXPENSE,
                food, BigDecimal.TEN, TODAY.plusDays(1), ""), "future date");
        assertThrows(ValidationException.class, () -> env.ctx.transactions().add(user.id(), TransactionType.EXPENSE,
                food, BigDecimal.TEN, null, ""));
        assertThrows(ValidationException.class, () -> env.ctx.transactions().add(user.id(), TransactionType.EXPENSE,
                food, BigDecimal.TEN, LocalDate.of(1990, 1, 1), ""));
    }

    @Test
    void categoryMustMatchTypeAndBeUsable() {
        assertThrows(ValidationException.class, () -> env.ctx.transactions().add(user.id(), TransactionType.INCOME,
                food, BigDecimal.TEN, TODAY, ""), "expense category used for income");
        env.ctx.categories().setArchived(user.id(), food, true);
        assertThrows(ValidationException.class, () -> env.ctx.transactions().add(user.id(), TransactionType.EXPENSE,
                food, BigDecimal.TEN, TODAY, ""), "archived category");
        assertThrows(ValidationException.class, () -> env.ctx.transactions().add(user.id(), TransactionType.EXPENSE,
                99999, BigDecimal.TEN, TODAY, ""), "unknown category");
    }

    @Test
    void sqlInjectionTextIsStoredAsPlainText() {
        String evil = "'; DROP TABLE transactions; --";
        int id = env.ctx.transactions().add(user.id(), TransactionType.EXPENSE, food, BigDecimal.TEN, TODAY, evil).id();
        assertEquals(evil, env.ctx.transactions().find(user.id(), id).description());
        assertEquals(1, env.ctx.transactions().search(user.id(), TransactionFilter.all()).size());
    }

    @Test
    void overlongDescriptionIsRejected() {
        assertThrows(ValidationException.class, () -> env.ctx.transactions().add(user.id(), TransactionType.EXPENSE,
                food, BigDecimal.TEN, TODAY, "x".repeat(256)));
    }

    @Test
    void anotherUserCannotSeeEditOrDeleteMyTransaction() {
        int id = env.ctx.transactions().add(user.id(), TransactionType.EXPENSE, food, BigDecimal.TEN, TODAY, "mine").id();
        User other = env.register("b@example.com");
        int otherFood = env.category(other.id(), "Food", TransactionType.EXPENSE).id();

        assertThrows(ValidationException.class, () -> env.ctx.transactions().find(other.id(), id));
        assertThrows(ValidationException.class, () -> env.ctx.transactions().delete(other.id(), id));
        assertThrows(ValidationException.class, () -> env.ctx.transactions().update(other.id(), id,
                TransactionType.EXPENSE, otherFood, BigDecimal.ONE, TODAY, "hacked"));
        assertTrue(env.ctx.transactions().search(other.id(), TransactionFilter.all()).isEmpty());
        assertEquals("mine", env.ctx.transactions().find(user.id(), id).description());
    }

    @Test
    void cannotRecordAnotherUsersCategoryAgainstMyAccount() {
        User other = env.register("b@example.com");
        int othersFood = env.category(other.id(), "Food", TransactionType.EXPENSE).id();
        assertThrows(ValidationException.class, () -> env.ctx.transactions().add(user.id(),
                TransactionType.EXPENSE, othersFood, BigDecimal.TEN, TODAY, ""));
    }

    @Test
    void editingRevalidatesAndRaisesBudgetAlerts() {
        env.ctx.budgets().setBudget(user.id(), YearMonth.of(2026, 11), null, new BigDecimal("1000"));
        int id = env.ctx.transactions().add(user.id(), TransactionType.EXPENSE, food, new BigDecimal("100"), TODAY, "a").id();
        assertEquals(TestEnv.money("100"), env.ctx.budgets().usageForMonth(user.id(), YearMonth.of(2026, 11)).get(0).spent());

        var result = env.ctx.transactions().update(user.id(), id, TransactionType.EXPENSE, food,
                new BigDecimal("1200"), TODAY, "bigger");
        assertEquals(BudgetStatus.EXCEEDED, result.alerts().get(0).status());
        assertEquals(TestEnv.money("1200"), env.ctx.budgets().usageForMonth(user.id(), YearMonth.of(2026, 11)).get(0).spent());

        assertThrows(ValidationException.class, () -> env.ctx.transactions().update(user.id(), id,
                TransactionType.EXPENSE, food, BigDecimal.ZERO, TODAY, "bad"));
        assertEquals(TestEnv.money("1200"), env.ctx.transactions().find(user.id(), id).amount(), "failed edit changes nothing");
    }

    @Test
    void movingAnExpenseToAnotherMonthMovesItsBudgetUsage() {
        env.ctx.budgets().setBudget(user.id(), YearMonth.of(2026, 11), null, new BigDecimal("1000"));
        int id = env.ctx.transactions().add(user.id(), TransactionType.EXPENSE, food, new BigDecimal("900"), TODAY, "").id();
        env.ctx.transactions().update(user.id(), id, TransactionType.EXPENSE, food, new BigDecimal("900"),
                LocalDate.of(2026, 10, 15), "");
        assertEquals(TestEnv.money("0"), env.ctx.budgets().usageForMonth(user.id(), YearMonth.of(2026, 11)).get(0).spent());
    }

    @Test
    void deleteRemovesTheTransactionAndUpdatesTotals() {
        int id = env.ctx.transactions().add(user.id(), TransactionType.EXPENSE, food, new BigDecimal("40"), TODAY, "").id();
        env.ctx.transactions().delete(user.id(), id);
        assertEquals(TestEnv.money("0"), env.ctx.reports().summary(user.id(), null, null).expense());
        assertThrows(ValidationException.class, () -> env.ctx.transactions().delete(user.id(), id));
    }

    @Test
    void searchFiltersByDateTypeCategoryAndText() {
        env.ctx.transactions().add(user.id(), TransactionType.EXPENSE, food, new BigDecimal("10"), LocalDate.of(2026, 10, 1), "Momo at café");
        env.ctx.transactions().add(user.id(), TransactionType.EXPENSE, food, new BigDecimal("20"), LocalDate.of(2026, 10, 20), "Groceries");
        env.ctx.transactions().add(user.id(), TransactionType.INCOME, salary, new BigDecimal("30"), LocalDate.of(2026, 10, 25), "Pay");

        TransactionFilter all = TransactionFilter.all();
        assertEquals(3, env.ctx.transactions().search(user.id(), all).size());
        assertEquals(2, env.ctx.transactions().search(user.id(), new TransactionFilter(null, null, TransactionType.EXPENSE, null, null, 0)).size());
        assertEquals(1, env.ctx.transactions().search(user.id(), new TransactionFilter(LocalDate.of(2026, 10, 15), LocalDate.of(2026, 10, 22), null, null, null, 0)).size());
        assertEquals(1, env.ctx.transactions().search(user.id(), new TransactionFilter(null, null, null, null, "momo", 0)).size());
        assertEquals(1, env.ctx.transactions().search(user.id(), new TransactionFilter(null, null, null, salary, null, 0)).size());
        assertEquals(2, env.ctx.transactions().search(user.id(), all.withLimit(2)).size());
        List<Transaction> sorted = env.ctx.transactions().search(user.id(), all);
        assertEquals(LocalDate.of(2026, 10, 25), sorted.get(0).date(), "newest first");
        assertThrows(ValidationException.class, () -> env.ctx.transactions().search(user.id(),
                new TransactionFilter(TODAY, TODAY.minusDays(1), null, null, null, 0)));
    }

    @Test
    void everyChangeIsAudited() {
        int id = env.ctx.transactions().add(user.id(), TransactionType.EXPENSE, food, BigDecimal.TEN, TODAY, "").id();
        env.ctx.transactions().update(user.id(), id, TransactionType.EXPENSE, food, BigDecimal.ONE, TODAY, "");
        env.ctx.transactions().delete(user.id(), id);
        List<String> actions = env.ctx.audit().recent(user.id(), 10).stream()
                .filter(e -> e.entity().equals("transaction")).map(e -> e.action()).toList();
        assertEquals(List.of("DELETE", "UPDATE", "CREATE"), actions);
    }
}
