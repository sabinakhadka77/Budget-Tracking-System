package np.edu.semester.budget.service;

import np.edu.semester.budget.exception.DataAccessException;
import np.edu.semester.budget.exception.ValidationException;
import np.edu.semester.budget.model.GoalProgress;
import np.edu.semester.budget.model.SavingsGoal;
import np.edu.semester.budget.model.Transaction;
import np.edu.semester.budget.model.TransactionFilter;
import np.edu.semester.budget.model.TransactionType;
import np.edu.semester.budget.model.User;
import np.edu.semester.budget.support.TestEnv;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SavingsGoalServiceTest {

    private static final LocalDate DAY = LocalDate.of(2026, 11, 1);

    private TestEnv env;
    private User user;
    private SavingsGoal goal;

    @BeforeEach
    void setUp() {
        env = new TestEnv();
        user = env.register("a@example.com");
        goal = env.ctx.goals().create(user.id(), "Laptop", new BigDecimal("1000"), null);
    }

    private static BigDecimal d(String v) {
        return new BigDecimal(v);
    }

    private List<Transaction> allTransactions() {
        return env.ctx.transactions().search(user.id(), TransactionFilter.all());
    }

    @Test
    void contributionRaisesProgress() {
        GoalProgress p = env.ctx.goals().contribute(user.id(), goal.id(), d("250"), DAY, false);
        assertEquals(d("250.00"), p.goal().current());
        assertEquals(d("25.00"), p.percent());
        assertEquals(d("750.00"), p.remaining());
        assertFalse(p.completed());
        assertEquals(1, env.ctx.goals().history(user.id(), goal.id()).size());
        assertTrue(allTransactions().isEmpty(), "no expense unless requested");
    }

    @Test
    void contributionCanCreateLinkedSavingsExpense() {
        env.ctx.goals().contribute(user.id(), goal.id(), d("300"), DAY, true);
        List<Transaction> txs = allTransactions();
        assertEquals(1, txs.size());
        Transaction t = txs.get(0);
        assertEquals(TransactionType.EXPENSE, t.type());
        assertEquals("Savings", t.categoryName());
        assertEquals(d("300.00"), t.amount());
        assertTrue(t.isGoalLinked());
    }

    @Test
    void failureHalfwayRollsBackGoalContributionAndExpense() {
        env.ctx.goals().contribute(user.id(), goal.id(), d("100"), DAY, false);
        int contributionsBefore = env.store.allContributions().size();
        int rollbacksBefore = env.store.rollbacks;

        // the third step (inserting the linked expense) fails, after the contribution row and the goal update
        env.store.beforeTransactionInsert = () -> {
            throw new DataAccessException("simulated database failure");
        };
        assertThrows(DataAccessException.class,
                () -> env.ctx.goals().contribute(user.id(), goal.id(), d("200"), DAY, true));

        assertEquals(d("100.00"), env.store.goal(goal.id()).orElseThrow().current(), "goal amount unchanged");
        assertEquals(contributionsBefore, env.store.allContributions().size(), "no contribution row left behind");
        assertEquals(0, env.store.transactionCount(), "no expense left behind");
        assertEquals(rollbacksBefore + 1, env.store.rollbacks);
        // no audit row for the failed attempt either
        assertTrue(env.store.auditEntries().stream().noneMatch(e -> e.entity().equals("contribution")
                && e.details().contains("200")));
    }

    @Test
    void goalCompletesAtExactlyTheTarget() {
        env.ctx.goals().contribute(user.id(), goal.id(), d("600"), DAY, false);
        GoalProgress p = env.ctx.goals().contribute(user.id(), goal.id(), d("400"), DAY, false);
        assertTrue(p.completed());
        assertEquals(d("100.00"), p.percent());
        assertEquals(d("0.00"), p.remaining());
        assertThrows(ValidationException.class, () -> env.ctx.goals().contribute(user.id(), goal.id(), d("1"), DAY, false));
    }

    @Test
    void overContributionIsRejectedAndNothingIsSaved() {
        env.ctx.goals().contribute(user.id(), goal.id(), d("900"), DAY, false);
        assertThrows(ValidationException.class,
                () -> env.ctx.goals().contribute(user.id(), goal.id(), d("100.01"), DAY, true));
        assertEquals(d("900.00"), env.store.goal(goal.id()).orElseThrow().current());
        assertEquals(1, env.store.allContributions().size());
        assertEquals(0, env.store.transactionCount());
    }

    @Test
    void invalidContributionInputsAreRejected() {
        assertThrows(ValidationException.class, () -> env.ctx.goals().contribute(user.id(), goal.id(), d("0"), DAY, false));
        assertThrows(ValidationException.class, () -> env.ctx.goals().contribute(user.id(), goal.id(), d("-10"), DAY, false));
        assertThrows(ValidationException.class,
                () -> env.ctx.goals().contribute(user.id(), goal.id(), d("10"), DAY.plusDays(1), false));
        assertThrows(ValidationException.class, () -> env.ctx.goals().contribute(user.id(), goal.id(), d("10"), null, false));
    }

    @Test
    void anotherUserCannotTouchMyGoal() {
        User other = env.register("b@example.com");
        assertThrows(ValidationException.class, () -> env.ctx.goals().contribute(other.id(), goal.id(), d("10"), DAY, false));
        assertThrows(ValidationException.class, () -> env.ctx.goals().history(other.id(), goal.id()));
        assertThrows(ValidationException.class, () -> env.ctx.goals().delete(other.id(), goal.id()));
        assertThrows(ValidationException.class,
                () -> env.ctx.goals().update(other.id(), goal.id(), "Hacked", d("5"), null));
        assertTrue(env.ctx.goals().listProgress(other.id()).isEmpty());
        assertEquals("Laptop", env.ctx.goals().listProgress(user.id()).get(0).goal().title());
    }

    @Test
    void targetCannotDropBelowAmountAlreadySaved() {
        env.ctx.goals().contribute(user.id(), goal.id(), d("500"), DAY, false);
        assertThrows(ValidationException.class, () -> env.ctx.goals().update(user.id(), goal.id(), "Laptop", d("499.99"), null));
        env.ctx.goals().update(user.id(), goal.id(), "Better laptop", d("500"), null);
        GoalProgress p = env.ctx.goals().listProgress(user.id()).get(0);
        assertEquals("Better laptop", p.goal().title());
        assertTrue(p.completed());
    }

    @Test
    void goalValidation() {
        assertThrows(ValidationException.class, () -> env.ctx.goals().create(user.id(), " ", d("100"), null));
        assertThrows(ValidationException.class, () -> env.ctx.goals().create(user.id(), "X", d("0"), null));
        assertThrows(ValidationException.class, () -> env.ctx.goals().create(user.id(), "X", d("100"), LocalDate.of(1990, 1, 1)));
    }

    @Test
    void goalLinkedExpenseCannotBeEditedOrDeletedFromTheTransactionsTab() {
        env.ctx.goals().contribute(user.id(), goal.id(), d("300"), DAY, true);
        Transaction linked = allTransactions().get(0);
        assertThrows(ValidationException.class, () -> env.ctx.transactions().delete(user.id(), linked.id()));
        assertThrows(ValidationException.class, () -> env.ctx.transactions().update(user.id(), linked.id(),
                TransactionType.EXPENSE, linked.categoryId(), d("1"), DAY, ""));
        assertEquals(1, allTransactions().size());
    }

    @Test
    void deletingAGoalKeepsTheExpensesButUnlinksThem() {
        env.ctx.goals().contribute(user.id(), goal.id(), d("300"), DAY, true);
        env.ctx.goals().delete(user.id(), goal.id());
        assertTrue(env.ctx.goals().listProgress(user.id()).isEmpty());
        List<Transaction> txs = allTransactions();
        assertEquals(1, txs.size());
        assertFalse(txs.get(0).isGoalLinked());
    }
}
