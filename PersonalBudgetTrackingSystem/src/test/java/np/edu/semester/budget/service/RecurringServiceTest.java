package np.edu.semester.budget.service;

import np.edu.semester.budget.exception.ValidationException;
import np.edu.semester.budget.model.Frequency;
import np.edu.semester.budget.model.RecurringTransaction;
import np.edu.semester.budget.model.Transaction;
import np.edu.semester.budget.model.TransactionFilter;
import np.edu.semester.budget.model.TransactionType;
import np.edu.semester.budget.model.User;
import np.edu.semester.budget.support.TestEnv;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecurringServiceTest {

    private TestEnv env;   // "today" is 2026-11-01
    private User user;
    private int rent;

    @BeforeEach
    void setUp() {
        env = new TestEnv();
        user = env.register("a@example.com");
        rent = env.category(user.id(), "Rent", TransactionType.EXPENSE).id();
    }

    @Test
    void nextOccurrenceDoesNotDriftAtMonthEnd() {
        LocalDate anchor = LocalDate.of(2026, 1, 31);
        LocalDate d = anchor;
        LocalDate[] expected = {LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 31), LocalDate.of(2026, 4, 30),
                LocalDate.of(2026, 5, 31)};
        for (LocalDate e : expected) {
            d = RecurringService.nextOccurrence(anchor, d, Frequency.MONTHLY);
            assertEquals(e, d);
        }
        assertEquals(LocalDate.of(2026, 11, 8), RecurringService.nextOccurrence(anchor, LocalDate.of(2026, 11, 1), Frequency.WEEKLY));
    }

    @Test
    void missedMonthlyOccurrencesAreGeneratedAtNextLogin() {
        // rent started 3 months ago and the user has been away
        env.ctx.recurring().create(user.id(), TransactionType.EXPENSE, rent, new BigDecimal("12000"), "Rent",
                Frequency.MONTHLY, LocalDate.of(2026, 8, 1));
        int created = env.ctx.recurring().processDue(user.id());
        assertEquals(4, created, "Aug 1, Sep 1, Oct 1 and Nov 1");

        List<Transaction> rows = env.ctx.transactions().search(user.id(), TransactionFilter.all());
        assertEquals(List.of(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 10, 1), LocalDate.of(2026, 9, 1),
                LocalDate.of(2026, 8, 1)), rows.stream().map(Transaction::date).toList());
        assertEquals(LocalDate.of(2026, 12, 1), env.ctx.recurring().list(user.id()).get(0).nextDueDate());
    }

    @Test
    void runningTwiceNeverDuplicates() {
        env.ctx.recurring().create(user.id(), TransactionType.EXPENSE, rent, new BigDecimal("12000"), "Rent",
                Frequency.MONTHLY, LocalDate.of(2026, 10, 1));
        assertEquals(2, env.ctx.recurring().processDue(user.id()));
        assertEquals(0, env.ctx.recurring().processDue(user.id()));
        assertEquals(2, env.ctx.transactions().search(user.id(), TransactionFilter.all()).size());
    }

    @Test
    void futureStartDateCreatesNothingUntilDue() {
        env.ctx.recurring().create(user.id(), TransactionType.EXPENSE, rent, BigDecimal.TEN, "",
                Frequency.WEEKLY, LocalDate.of(2026, 11, 10));
        assertEquals(0, env.ctx.recurring().processDue(user.id()));
        env.clock.advance(Duration.ofDays(15));      // now Nov 16: Nov 10 is due, Nov 17 is not
        assertEquals(1, env.ctx.recurring().processDue(user.id()));
    }

    @Test
    void weeklyItemsCatchUpWeekByWeek() {
        env.ctx.recurring().create(user.id(), TransactionType.INCOME,
                env.category(user.id(), "Salary", TransactionType.INCOME).id(), new BigDecimal("100"), "Tips",
                Frequency.WEEKLY, LocalDate.of(2026, 10, 11));
        assertEquals(4, env.ctx.recurring().processDue(user.id()), "Oct 11, 18, 25 and Nov 1");
    }

    @Test
    void pausedItemsAreSkippedAndResumeKeepsTheirSchedule() {
        RecurringTransaction r = env.ctx.recurring().create(user.id(), TransactionType.EXPENSE, rent, BigDecimal.TEN,
                "", Frequency.MONTHLY, LocalDate.of(2026, 10, 1));
        env.ctx.recurring().setActive(user.id(), r.id(), false);
        assertEquals(0, env.ctx.recurring().processDue(user.id()));
        env.ctx.recurring().setActive(user.id(), r.id(), true);
        assertEquals(2, env.ctx.recurring().processDue(user.id()));
    }

    @Test
    void aVeryOldStartDateIsCappedPerRun() {
        env.ctx.recurring().create(user.id(), TransactionType.EXPENSE, rent, BigDecimal.TEN, "",
                Frequency.WEEKLY, LocalDate.of(2010, 1, 1));
        assertEquals(RecurringService.MAX_CATCH_UP, env.ctx.recurring().processDue(user.id()));
    }

    @Test
    void usersOnlyProcessTheirOwnItems() {
        env.ctx.recurring().create(user.id(), TransactionType.EXPENSE, rent, BigDecimal.TEN, "",
                Frequency.MONTHLY, LocalDate.of(2026, 10, 1));
        User other = env.register("b@example.com");
        assertEquals(0, env.ctx.recurring().processDue(other.id()));
        assertTrue(env.ctx.recurring().list(other.id()).isEmpty());
        int id = env.ctx.recurring().list(user.id()).get(0).id();
        assertThrows(ValidationException.class, () -> env.ctx.recurring().delete(other.id(), id));
        assertThrows(ValidationException.class, () -> env.ctx.recurring().setActive(other.id(), id, false));
    }

    @Test
    void validation() {
        assertThrows(ValidationException.class, () -> env.ctx.recurring().create(user.id(), TransactionType.EXPENSE,
                rent, BigDecimal.ZERO, "", Frequency.MONTHLY, LocalDate.of(2026, 11, 1)));
        assertThrows(ValidationException.class, () -> env.ctx.recurring().create(user.id(), TransactionType.INCOME,
                rent, BigDecimal.TEN, "", Frequency.MONTHLY, LocalDate.of(2026, 11, 1)), "expense category for income");
        assertThrows(ValidationException.class, () -> env.ctx.recurring().create(user.id(), TransactionType.EXPENSE,
                rent, BigDecimal.TEN, "", Frequency.MONTHLY, null));
    }
}
