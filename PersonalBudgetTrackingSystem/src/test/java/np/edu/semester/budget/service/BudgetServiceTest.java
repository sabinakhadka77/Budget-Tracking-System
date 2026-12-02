package np.edu.semester.budget.service;

import np.edu.semester.budget.exception.ValidationException;
import np.edu.semester.budget.model.BudgetStatus;
import np.edu.semester.budget.model.BudgetUsage;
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

class BudgetServiceTest {

    private static final YearMonth NOV = YearMonth.of(2026, 11);
    private static final LocalDate DAY = LocalDate.of(2026, 11, 1);

    private TestEnv env;
    private User user;

    @BeforeEach
    void setUp() {
        env = new TestEnv();
        user = env.register("a@example.com");
    }

    private static BigDecimal d(String v) {
        return new BigDecimal(v);
    }

    @Test
    void thresholdsAtExactBoundaries() {
        BigDecimal limit = d("1000.00");
        assertEquals(BudgetStatus.NORMAL, BudgetService.classify(d("0.00"), limit));
        assertEquals(BudgetStatus.NORMAL, BudgetService.classify(d("799.99"), limit));
        assertEquals(BudgetStatus.WARNING, BudgetService.classify(d("800.00"), limit));   // exactly 80%
        assertEquals(BudgetStatus.WARNING, BudgetService.classify(d("999.99"), limit));
        assertEquals(BudgetStatus.WARNING, BudgetService.classify(d("1000.00"), limit));  // exactly 100% is still WARNING
        assertEquals(BudgetStatus.EXCEEDED, BudgetService.classify(d("1000.01"), limit)); // 100.01%
    }

    @Test
    void thresholdsAreExactEvenWhenPercentageWouldRoundUp() {
        // 79.996% rounds to 80.00 for display, but the status must still be NORMAL
        assertEquals(BudgetStatus.NORMAL, BudgetService.classify(d("7999.60"), d("10000.00")));
        // 100.004% rounds to 100.00 for display, but the status must be EXCEEDED
        assertEquals(BudgetStatus.EXCEEDED, BudgetService.classify(d("10000.40"), d("10000.00")));
    }

    @Test
    void classifyRejectsNonPositiveLimit() {
        assertThrows(IllegalArgumentException.class, () -> BudgetService.classify(d("1"), BigDecimal.ZERO));
    }

    @Test
    void overallBudgetProgressesNormalWarningExceeded() {
        env.income(user.id(), "Salary", "50000", DAY);
        env.ctx.budgets().setBudget(user.id(), NOV, null, d("1000"));

        env.expense(user.id(), "Food", "799.99", DAY);
        assertEquals(BudgetStatus.NORMAL, env.ctx.budgets().usageForMonth(user.id(), NOV).get(0).status());

        env.expense(user.id(), "Food", "0.01", DAY);                      // total 800.00
        assertEquals(BudgetStatus.WARNING, env.ctx.budgets().usageForMonth(user.id(), NOV).get(0).status());

        env.expense(user.id(), "Rent", "200.00", DAY);                    // total 1000.00
        BudgetUsage atLimit = env.ctx.budgets().usageForMonth(user.id(), NOV).get(0);
        assertEquals(BudgetStatus.WARNING, atLimit.status());
        assertEquals(d("100.00"), atLimit.percent());
        assertEquals(d("0.00"), atLimit.remaining());

        env.expense(user.id(), "Rent", "0.01", DAY);                      // total 1000.01
        assertEquals(BudgetStatus.EXCEEDED, env.ctx.budgets().usageForMonth(user.id(), NOV).get(0).status());
    }

    @Test
    void incomeDoesNotCountAsSpending() {
        env.ctx.budgets().setBudget(user.id(), NOV, null, d("1000"));
        env.income(user.id(), "Salary", "5000", DAY);
        BudgetUsage u = env.ctx.budgets().usageForMonth(user.id(), NOV).get(0);
        assertEquals(d("0.00"), u.spent());
        assertEquals(BudgetStatus.NORMAL, u.status());
    }

    @Test
    void spendingOutsideTheMonthIsIgnored() {
        env.ctx.budgets().setBudget(user.id(), NOV, null, d("1000"));
        env.expense(user.id(), "Food", "900", LocalDate.of(2026, 10, 31));
        assertEquals(d("0.00"), env.ctx.budgets().usageForMonth(user.id(), NOV).get(0).spent());
    }

    @Test
    void categoryBudgetOnlyCountsItsOwnCategory() {
        int food = env.category(user.id(), "Food", TransactionType.EXPENSE).id();
        env.ctx.budgets().setBudget(user.id(), NOV, food, d("500"));
        env.expense(user.id(), "Food", "450", DAY);
        env.expense(user.id(), "Rent", "9000", DAY);
        BudgetUsage u = env.ctx.budgets().usageForMonth(user.id(), NOV).get(0);
        assertEquals(d("450.00"), u.spent());
        assertEquals(BudgetStatus.WARNING, u.status());
        assertEquals("Food", u.label());
    }

    @Test
    void overallBudgetIsListedFirst() {
        int food = env.category(user.id(), "Food", TransactionType.EXPENSE).id();
        env.ctx.budgets().setBudget(user.id(), NOV, food, d("500"));
        env.ctx.budgets().setBudget(user.id(), NOV, null, d("2000"));
        List<BudgetUsage> list = env.ctx.budgets().usageForMonth(user.id(), NOV);
        assertEquals(2, list.size());
        assertEquals(null, list.get(0).budget().categoryId());
    }

    @Test
    void settingTheSameBudgetAgainReplacesTheLimit() {
        env.ctx.budgets().setBudget(user.id(), NOV, null, d("1000"));
        env.ctx.budgets().setBudget(user.id(), NOV, null, d("1500"));
        List<BudgetUsage> list = env.ctx.budgets().usageForMonth(user.id(), NOV);
        assertEquals(1, list.size());
        assertEquals(d("1500.00"), list.get(0).budget().limit());
    }

    @Test
    void addingAnExpenseReturnsTheAlertItTriggers() {
        env.ctx.budgets().setBudget(user.id(), NOV, null, d("1000"));
        int food = env.category(user.id(), "Food", TransactionType.EXPENSE).id();
        var quiet = env.ctx.transactions().add(user.id(), TransactionType.EXPENSE, food, d("100"), DAY, "");
        assertTrue(quiet.alerts().isEmpty());
        var warn = env.ctx.transactions().add(user.id(), TransactionType.EXPENSE, food, d("750"), DAY, "");
        assertEquals(1, warn.alerts().size());
        assertEquals(BudgetStatus.WARNING, warn.alerts().get(0).status());
        var over = env.ctx.transactions().add(user.id(), TransactionType.EXPENSE, food, d("200"), DAY, "");
        assertEquals(BudgetStatus.EXCEEDED, over.alerts().get(0).status());
    }

    @Test
    void invalidBudgetsAreRejected() {
        assertThrows(ValidationException.class, () -> env.ctx.budgets().setBudget(user.id(), NOV, null, d("0")));
        assertThrows(ValidationException.class, () -> env.ctx.budgets().setBudget(user.id(), NOV, null, d("-5")));
        assertThrows(ValidationException.class, () -> env.ctx.budgets().setBudget(user.id(), null, null, d("5")));
        int salary = env.category(user.id(), "Salary", TransactionType.INCOME).id();
        assertThrows(ValidationException.class, () -> env.ctx.budgets().setBudget(user.id(), NOV, salary, d("5")),
                "a budget cannot be set on an income category");
    }

    @Test
    void budgetsAreIsolatedBetweenUsers() {
        User other = env.register("b@example.com");
        env.ctx.budgets().setBudget(user.id(), NOV, null, d("1000"));
        assertTrue(env.ctx.budgets().usageForMonth(other.id(), NOV).isEmpty());
        int foreignBudgetId = env.ctx.budgets().usageForMonth(user.id(), NOV).get(0).budget().id();
        assertThrows(ValidationException.class, () -> env.ctx.budgets().deleteBudget(other.id(), foreignBudgetId));
        assertEquals(1, env.ctx.budgets().usageForMonth(user.id(), NOV).size());
    }
}
