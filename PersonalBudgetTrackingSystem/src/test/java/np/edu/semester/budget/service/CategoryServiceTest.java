package np.edu.semester.budget.service;

import np.edu.semester.budget.exception.ValidationException;
import np.edu.semester.budget.model.Category;
import np.edu.semester.budget.model.Frequency;
import np.edu.semester.budget.model.TransactionFilter;
import np.edu.semester.budget.model.TransactionType;
import np.edu.semester.budget.model.User;
import np.edu.semester.budget.support.TestEnv;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CategoryServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 1);
    private TestEnv env;
    private User user;

    @BeforeEach
    void setUp() {
        env = new TestEnv();
        user = env.register("a@example.com");
    }

    @Test
    void namesAreUniquePerUserAndTypeIgnoringCase() {
        assertThrows(ValidationException.class, () -> env.ctx.categories().create(user.id(), "food", TransactionType.EXPENSE));
        assertThrows(ValidationException.class, () -> env.ctx.categories().create(user.id(), "  FOOD  ", TransactionType.EXPENSE));
        // same name under the other type is allowed ("Other" exists for both by default; "Food" does not for income)
        env.ctx.categories().create(user.id(), "Food", TransactionType.INCOME);
        // and another user may have the same name
        User other = env.register("b@example.com");
        assertEquals("Food", env.category(other.id(), "Food", TransactionType.EXPENSE).name());
    }

    @Test
    void invalidNamesAreRejected() {
        assertThrows(ValidationException.class, () -> env.ctx.categories().create(user.id(), "  ", TransactionType.EXPENSE));
        assertThrows(ValidationException.class, () -> env.ctx.categories().create(user.id(), "x".repeat(51), TransactionType.EXPENSE));
        assertThrows(ValidationException.class, () -> env.ctx.categories().create(user.id(), "Pets", null));
    }

    @Test
    void renameKeepsUniqueness() {
        Category pets = env.ctx.categories().create(user.id(), "Pets", TransactionType.EXPENSE);
        assertThrows(ValidationException.class, () -> env.ctx.categories().rename(user.id(), pets.id(), "Rent"));
        env.ctx.categories().rename(user.id(), pets.id(), "Pet care");
        assertEquals("Pet care", env.category(user.id(), "Pet care", TransactionType.EXPENSE).name());
    }

    @Test
    void usedCategoryCannotBeDeletedButUnusedCanBe() {
        int food = env.category(user.id(), "Food", TransactionType.EXPENSE).id();
        env.expense(user.id(), "Food", "50", TODAY);
        ValidationException e = assertThrows(ValidationException.class, () -> env.ctx.categories().delete(user.id(), food));
        assertTrue(e.getMessage().contains("cannot be deleted"));

        Category pets = env.ctx.categories().create(user.id(), "Pets", TransactionType.EXPENSE);
        env.ctx.categories().delete(user.id(), pets.id());
        assertTrue(env.ctx.categories().list(user.id(), true).stream().noneMatch(c -> c.id() == pets.id()));
    }

    @Test
    void aCategoryWithABudgetOrRecurringItemCountsAsInUse() {
        Category pets = env.ctx.categories().create(user.id(), "Pets", TransactionType.EXPENSE);
        env.ctx.budgets().setBudget(user.id(), YearMonth.of(2026, 11), pets.id(), BigDecimal.TEN);
        assertThrows(ValidationException.class, () -> env.ctx.categories().delete(user.id(), pets.id()));

        Category gym = env.ctx.categories().create(user.id(), "Gym", TransactionType.EXPENSE);
        env.ctx.recurring().create(user.id(), TransactionType.EXPENSE, gym.id(), BigDecimal.TEN, "", Frequency.MONTHLY, TODAY);
        assertThrows(ValidationException.class, () -> env.ctx.categories().delete(user.id(), gym.id()));
    }

    @Test
    void archivedCategoriesAreHiddenFromPickListsButKeepTheirHistory() {
        int food = env.category(user.id(), "Food", TransactionType.EXPENSE).id();
        env.expense(user.id(), "Food", "50", TODAY);
        env.ctx.categories().setArchived(user.id(), food, true);
        assertTrue(env.ctx.categories().listActive(user.id(), TransactionType.EXPENSE).stream().noneMatch(c -> c.id() == food));
        assertTrue(env.ctx.categories().list(user.id(), true).stream().anyMatch(c -> c.id() == food && c.archived()));
        assertEquals(1, env.ctx.transactions().search(user.id(), TransactionFilter.all()).size());
        env.ctx.categories().setArchived(user.id(), food, false);
        assertTrue(env.ctx.categories().listActive(user.id(), TransactionType.EXPENSE).stream().anyMatch(c -> c.id() == food));
    }

    @Test
    void reassignMovesRecordsThenDeletes() {
        int food = env.category(user.id(), "Food", TransactionType.EXPENSE).id();
        int other = env.category(user.id(), "Other", TransactionType.EXPENSE).id();
        env.expense(user.id(), "Food", "50", TODAY);
        env.ctx.budgets().setBudget(user.id(), YearMonth.of(2026, 11), food, BigDecimal.TEN);

        env.ctx.categories().reassignAndDelete(user.id(), food, other);

        assertTrue(env.ctx.categories().list(user.id(), true).stream().noneMatch(c -> c.id() == food));
        var rows = env.ctx.transactions().search(user.id(), TransactionFilter.all());
        assertEquals(1, rows.size());
        assertEquals("Other", rows.get(0).categoryName());
        assertTrue(env.ctx.budgets().usageForMonth(user.id(), YearMonth.of(2026, 11)).isEmpty(), "budget on removed category dropped");
    }

    @Test
    void reassignRejectsBadTargets() {
        int food = env.category(user.id(), "Food", TransactionType.EXPENSE).id();
        int salary = env.category(user.id(), "Salary", TransactionType.INCOME).id();
        assertThrows(ValidationException.class, () -> env.ctx.categories().reassignAndDelete(user.id(), food, food));
        assertThrows(ValidationException.class, () -> env.ctx.categories().reassignAndDelete(user.id(), food, salary));
        User other = env.register("b@example.com");
        int othersOther = env.category(other.id(), "Other", TransactionType.EXPENSE).id();
        assertThrows(ValidationException.class, () -> env.ctx.categories().reassignAndDelete(user.id(), food, othersOther));
    }

    @Test
    void anotherUserCannotTouchMyCategory() {
        int food = env.category(user.id(), "Food", TransactionType.EXPENSE).id();
        User other = env.register("b@example.com");
        assertThrows(ValidationException.class, () -> env.ctx.categories().rename(other.id(), food, "Hacked"));
        assertThrows(ValidationException.class, () -> env.ctx.categories().delete(other.id(), food));
        assertThrows(ValidationException.class, () -> env.ctx.categories().setArchived(other.id(), food, true));
        assertFalse(env.category(user.id(), "Food", TransactionType.EXPENSE).archived());
    }

    @Test
    void savingsCategoryIsRecreatedIfMissing() {
        int savings = env.category(user.id(), "Savings", TransactionType.EXPENSE).id();
        env.ctx.categories().delete(user.id(), savings);
        assertEquals("Savings", env.ctx.categories().savingsCategory(user.id()).name());
    }
}
