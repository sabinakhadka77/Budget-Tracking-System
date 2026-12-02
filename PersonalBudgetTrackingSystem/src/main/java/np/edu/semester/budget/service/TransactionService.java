package np.edu.semester.budget.service;

import np.edu.semester.budget.dao.TransactionDAO;
import np.edu.semester.budget.dao.TransactionRunner;
import np.edu.semester.budget.exception.ValidationException;
import np.edu.semester.budget.model.Category;
import np.edu.semester.budget.model.SaveResult;
import np.edu.semester.budget.model.Transaction;
import np.edu.semester.budget.model.TransactionFilter;
import np.edu.semester.budget.model.TransactionType;
import np.edu.semester.budget.util.MoneyUtil;
import np.edu.semester.budget.util.Validator;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/**
 * Adds, edits, deletes and searches transactions. Every write is validated here first (the database CHECK
 * constraints are only the last line of defence), re-checks category ownership, is audited in the same
 * database transaction, and returns the budget alerts the new figures trigger.
 */
public final class TransactionService {

    private final TransactionDAO dao;
    private final CategoryService categories;
    private final BudgetService budgets;
    private final AuditService audit;
    private final TransactionRunner tx;
    private final Clock clock;

    public TransactionService(TransactionDAO dao, CategoryService categories, BudgetService budgets,
                              AuditService audit, TransactionRunner tx, Clock clock) {
        this.dao = dao;
        this.categories = categories;
        this.budgets = budgets;
        this.audit = audit;
        this.tx = tx;
        this.clock = clock;
    }

    public SaveResult add(int userId, TransactionType type, int categoryId, BigDecimal amount, LocalDate date,
                          String description) {
        Transaction t = validated(userId, 0, type, categoryId, amount, date, description);
        return tx.call(() -> {
            int id = dao.insert(t);
            audit.record(userId, "CREATE", "transaction", id, describe(t));
            return new SaveResult(id, alerts(t));
        });
    }

    public SaveResult update(int userId, int transactionId, TransactionType type, int categoryId,
                             BigDecimal amount, LocalDate date, String description) {
        Transaction t = validated(userId, transactionId, type, categoryId, amount, date, description);
        return tx.call(() -> {
            requireEditable(userId, transactionId);
            if (!dao.update(t)) {
                throw new ValidationException("That transaction was not found.");
            }
            audit.record(userId, "UPDATE", "transaction", transactionId, describe(t));
            return new SaveResult(transactionId, alerts(t));
        });
    }

    public void delete(int userId, int transactionId) {
        tx.run(() -> {
            Transaction existing = requireEditable(userId, transactionId);
            if (!dao.delete(userId, transactionId)) {
                throw new ValidationException("That transaction was not found.");
            }
            audit.record(userId, "DELETE", "transaction", transactionId, describe(existing));
        });
    }

    public Transaction find(int userId, int transactionId) {
        return dao.findById(userId, transactionId)
                .orElseThrow(() -> new ValidationException("That transaction was not found."));
    }

    public List<Transaction> search(int userId, TransactionFilter filter) {
        if (filter.from() != null && filter.to() != null && filter.from().isAfter(filter.to())) {
            throw new ValidationException("The 'from' date must not be after the 'to' date.");
        }
        return dao.search(userId, filter);
    }

    // ---------------------------------------------------------------- helpers

    private Transaction requireEditable(int userId, int transactionId) {
        Transaction existing = find(userId, transactionId);
        if (existing.isGoalLinked()) {
            throw new ValidationException("This expense was created by a savings goal contribution and is managed "
                    + "from the Savings Goals tab, so it cannot be changed here.");
        }
        return existing;
    }

    private Transaction validated(int userId, int id, TransactionType type, int categoryId, BigDecimal amount,
                                  LocalDate date, String description) {
        if (type == null) {
            throw new ValidationException("Type is required.");
        }
        Category category = categories.requireUsable(userId, categoryId, type);
        BigDecimal clean = MoneyUtil.requireAmount(amount, "Amount");
        Validator.requireDate(date, "Date");
        if (date.isAfter(LocalDate.now(clock))) {
            throw new ValidationException("The date cannot be in the future.");
        }
        String text = Validator.optionalText(description, "Description", 255);
        return new Transaction(id, userId, categoryId, category.name(), type, clean, date, text, null);
    }

    private List<np.edu.semester.budget.model.BudgetUsage> alerts(Transaction t) {
        if (t.type() != TransactionType.EXPENSE) {
            return List.of();
        }
        return budgets.alertsFor(t.userId(), t.categoryId(), t.date());
    }

    private static String describe(Transaction t) {
        return t.type() + " " + MoneyUtil.format(t.amount()) + " " + t.categoryName() + " on " + t.date();
    }
}
