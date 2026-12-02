package np.edu.semester.budget.dao;

import np.edu.semester.budget.model.Category;
import np.edu.semester.budget.model.TransactionType;

import java.util.List;
import java.util.Optional;

/** Every method takes {@code userId} and only ever touches that user's rows. */
public interface CategoryDAO {

    int insert(Category category);

    Optional<Category> findById(int userId, int id);

    Optional<Category> findByNameAndType(int userId, String name, TransactionType type);

    List<Category> findAll(int userId, boolean includeArchived);

    /** Returns false if the category does not exist for this user. */
    boolean update(int userId, int id, String name, boolean archived);

    boolean delete(int userId, int id);

    /** Number of transactions, recurring items and budgets that reference the category. */
    int countUsage(int userId, int id);

    /** Moves transactions and recurring items to {@code toId} and drops budgets that were set on {@code fromId}. */
    void reassign(int userId, int fromId, int toId);
}
