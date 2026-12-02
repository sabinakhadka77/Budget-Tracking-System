package np.edu.semester.budget.service;

import np.edu.semester.budget.dao.CategoryDAO;
import np.edu.semester.budget.dao.TransactionRunner;
import np.edu.semester.budget.exception.ValidationException;
import np.edu.semester.budget.model.Category;
import np.edu.semester.budget.model.TransactionType;
import np.edu.semester.budget.util.Validator;

import java.util.List;
import java.util.Optional;

/**
 * Category rules: default categories are seeded at registration, names are unique per user and type,
 * and a category that is in use can be archived or merged into another, but never deleted.
 */
public final class CategoryService {

    public static final String SAVINGS_CATEGORY = "Savings";

    static final List<String> DEFAULT_INCOME = List.of("Salary", "Business", "Interest", "Gift", "Other");
    static final List<String> DEFAULT_EXPENSE = List.of("Food", "Rent", "Transport", "Utilities", "Health",
            "Education", "Entertainment", "Shopping", SAVINGS_CATEGORY, "Other");

    private final CategoryDAO dao;
    private final TransactionRunner tx;
    private final AuditService audit;

    public CategoryService(CategoryDAO dao, TransactionRunner tx, AuditService audit) {
        this.dao = dao;
        this.tx = tx;
        this.audit = audit;
    }

    /** Creates the default categories for a new user (skipping any that already exist). */
    public void seedDefaults(int userId) {
        tx.run(() -> {
            for (String name : DEFAULT_INCOME) {
                ensure(userId, name, TransactionType.INCOME);
            }
            for (String name : DEFAULT_EXPENSE) {
                ensure(userId, name, TransactionType.EXPENSE);
            }
        });
    }

    private Category ensure(int userId, String name, TransactionType type) {
        Optional<Category> existing = dao.findByNameAndType(userId, name, type);
        if (existing.isPresent()) {
            return existing.get();
        }
        int id = dao.insert(new Category(0, userId, name, type, false));
        return new Category(id, userId, name, type, false);
    }

    public List<Category> list(int userId, boolean includeArchived) {
        return dao.findAll(userId, includeArchived);
    }

    /** Active categories of one type, for pick-lists. */
    public List<Category> listActive(int userId, TransactionType type) {
        return dao.findAll(userId, false).stream().filter(c -> c.type() == type).toList();
    }

    public Category create(int userId, String name, TransactionType type) {
        String clean = Validator.requireText(name, "Category name", 50);
        if (type == null) {
            throw new ValidationException("Category type is required.");
        }
        return tx.call(() -> {
            if (dao.findByNameAndType(userId, clean, type).isPresent()) {
                throw new ValidationException("You already have a " + type.label().toLowerCase()
                        + " category called \"" + clean + "\".");
            }
            int id = dao.insert(new Category(0, userId, clean, type, false));
            audit.record(userId, "CREATE", "category", id, type + " " + clean);
            return new Category(id, userId, clean, type, false);
        });
    }

    public void rename(int userId, int categoryId, String newName) {
        String clean = Validator.requireText(newName, "Category name", 50);
        tx.run(() -> {
            Category c = require(userId, categoryId);
            Optional<Category> clash = dao.findByNameAndType(userId, clean, c.type());
            if (clash.isPresent() && clash.get().id() != c.id()) {
                throw new ValidationException("You already have a " + c.type().label().toLowerCase()
                        + " category called \"" + clean + "\".");
            }
            dao.update(userId, categoryId, clean, c.archived());
            audit.record(userId, "UPDATE", "category", categoryId, "Renamed " + c.name() + " to " + clean);
        });
    }

    public void setArchived(int userId, int categoryId, boolean archived) {
        tx.run(() -> {
            Category c = require(userId, categoryId);
            dao.update(userId, categoryId, c.name(), archived);
            audit.record(userId, "UPDATE", "category", categoryId, (archived ? "Archived " : "Restored ") + c.name());
        });
    }

    /** Deletes an unused category. A category with transactions, recurring items or budgets is rejected. */
    public void delete(int userId, int categoryId) {
        tx.run(() -> {
            Category c = require(userId, categoryId);
            int uses = dao.countUsage(userId, categoryId);
            if (uses > 0) {
                throw new ValidationException("\"" + c.name() + "\" is used by " + uses + " record(s) and cannot be "
                        + "deleted. Archive it, or move its records to another category first.");
            }
            dao.delete(userId, categoryId);
            audit.record(userId, "DELETE", "category", categoryId, c.type() + " " + c.name());
        });
    }

    /**
     * Moves every transaction and recurring item from one category to another of the same type, then
     * deletes the emptied category. Budgets that were set on the removed category are dropped.
     */
    public void reassignAndDelete(int userId, int fromId, int toId) {
        if (fromId == toId) {
            throw new ValidationException("Choose a different category to move the records to.");
        }
        tx.run(() -> {
            Category from = require(userId, fromId);
            Category to = require(userId, toId);
            if (from.type() != to.type()) {
                throw new ValidationException("Records can only be moved to a category of the same type.");
            }
            if (to.archived()) {
                throw new ValidationException("Choose a category that is not archived.");
            }
            dao.reassign(userId, fromId, toId);
            dao.delete(userId, fromId);
            audit.record(userId, "DELETE", "category", fromId, "Merged " + from.name() + " into " + to.name());
        });
    }

    /**
     * Loads a category that a new transaction may use: it must belong to the user, match the
     * transaction type, and not be archived.
     */
    public Category requireUsable(int userId, int categoryId, TransactionType type) {
        Category c = require(userId, categoryId);
        if (c.type() != type) {
            throw new ValidationException("The category \"" + c.name() + "\" is an " + c.type().label().toLowerCase()
                    + " category, so it cannot be used for " + type.label().toLowerCase() + ".");
        }
        if (c.archived()) {
            throw new ValidationException("The category \"" + c.name() + "\" is archived. Restore it or choose another.");
        }
        return c;
    }

    /** The user's "Savings" expense category, created if it was deleted. */
    public Category savingsCategory(int userId) {
        return tx.call(() -> ensure(userId, SAVINGS_CATEGORY, TransactionType.EXPENSE));
    }

    private Category require(int userId, int categoryId) {
        return dao.findById(userId, categoryId)
                .orElseThrow(() -> new ValidationException("That category was not found."));
    }
}
