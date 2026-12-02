package np.edu.semester.budget.service;

import np.edu.semester.budget.dao.RecurringDAO;
import np.edu.semester.budget.dao.TransactionDAO;
import np.edu.semester.budget.dao.TransactionRunner;
import np.edu.semester.budget.exception.ValidationException;
import np.edu.semester.budget.model.Category;
import np.edu.semester.budget.model.Frequency;
import np.edu.semester.budget.model.RecurringTransaction;
import np.edu.semester.budget.model.Transaction;
import np.edu.semester.budget.model.TransactionType;
import np.edu.semester.budget.util.MoneyUtil;
import np.edu.semester.budget.util.Validator;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Recurring income and expenses (salary, rent, subscriptions). {@link #processDue} runs at login and
 * creates every occurrence that fell due while the user was away, so nothing is missed.
 */
public final class RecurringService {

    /** Safety cap per item per run, so a start date years in the past cannot create an unbounded batch. */
    static final int MAX_CATCH_UP = 366;

    private final RecurringDAO recurring;
    private final TransactionDAO transactions;
    private final CategoryService categories;
    private final AuditService audit;
    private final TransactionRunner tx;
    private final Clock clock;

    public RecurringService(RecurringDAO recurring, TransactionDAO transactions, CategoryService categories,
                            AuditService audit, TransactionRunner tx, Clock clock) {
        this.recurring = recurring;
        this.transactions = transactions;
        this.categories = categories;
        this.audit = audit;
        this.tx = tx;
        this.clock = clock;
    }

    /**
     * The occurrence after {@code current}. Monthly dates are computed from the original start date, so a
     * rent that starts on 31 January goes 28 Feb, 31 Mar, 30 Apr... and never drifts to the 28th.
     */
    public static LocalDate nextOccurrence(LocalDate anchor, LocalDate current, Frequency frequency) {
        return switch (frequency) {
            case WEEKLY -> current.plusWeeks(1);
            case MONTHLY -> {
                long months = ChronoUnit.MONTHS.between(anchor.withDayOfMonth(1), current.withDayOfMonth(1));
                yield anchor.plusMonths(months + 1);
            }
        };
    }

    public RecurringTransaction create(int userId, TransactionType type, int categoryId, BigDecimal amount,
                                       String description, Frequency frequency, LocalDate startDate) {
        if (type == null || frequency == null) {
            throw new ValidationException("Type and frequency are required.");
        }
        BigDecimal clean = MoneyUtil.requireAmount(amount, "Amount");
        Validator.requireDate(startDate, "Start date");
        String text = Validator.optionalText(description, "Description", 255);
        return tx.call(() -> {
            Category c = categories.requireUsable(userId, categoryId, type);
            RecurringTransaction r = new RecurringTransaction(0, userId, categoryId, c.name(), type, clean, text,
                    frequency, startDate, startDate, true);
            int id = recurring.insert(r);
            audit.record(userId, "CREATE", "recurring", id, frequency + " " + type + " " + MoneyUtil.format(clean)
                    + " " + c.name());
            return new RecurringTransaction(id, userId, categoryId, c.name(), type, clean, text, frequency,
                    startDate, startDate, true);
        });
    }

    public List<RecurringTransaction> list(int userId) {
        return recurring.findAll(userId);
    }

    public void setActive(int userId, int id, boolean active) {
        tx.run(() -> {
            if (!recurring.setActive(userId, id, active)) {
                throw new ValidationException("That recurring item was not found.");
            }
            audit.record(userId, "UPDATE", "recurring", id, active ? "Resumed" : "Paused");
        });
    }

    public void delete(int userId, int id) {
        tx.run(() -> {
            if (!recurring.delete(userId, id)) {
                throw new ValidationException("That recurring item was not found.");
            }
            audit.record(userId, "DELETE", "recurring", id, null);
        });
    }

    /** Creates all due occurrences for the user and returns how many transactions were created. */
    public int processDue(int userId) {
        LocalDate today = LocalDate.now(clock);
        int created = 0;
        for (RecurringTransaction item : recurring.findDue(userId, today)) {
            created += tx.call(() -> generate(item, today));
        }
        return created;
    }

    private int generate(RecurringTransaction item, LocalDate today) {
        LocalDate due = item.nextDueDate();
        int count = 0;
        while (!due.isAfter(today) && count < MAX_CATCH_UP) {
            transactions.insert(new Transaction(0, item.userId(), item.categoryId(), item.categoryName(),
                    item.type(), item.amount(), due, item.description(), null));
            due = nextOccurrence(item.anchorDate(), due, item.frequency());
            count++;
        }
        recurring.updateNextDue(item.userId(), item.id(), due);
        audit.record(item.userId(), "CREATE", "recurring", item.id(),
                "Generated " + count + " " + item.type().label().toLowerCase() + " entr" + (count == 1 ? "y" : "ies"));
        return count;
    }
}
