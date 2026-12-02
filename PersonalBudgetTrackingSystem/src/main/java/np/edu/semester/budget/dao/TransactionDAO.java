package np.edu.semester.budget.dao;

import np.edu.semester.budget.model.CategoryTotal;
import np.edu.semester.budget.model.MonthlyTotal;
import np.edu.semester.budget.model.Transaction;
import np.edu.semester.budget.model.TransactionFilter;
import np.edu.semester.budget.model.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Every method takes {@code userId} and only ever touches that user's rows. */
public interface TransactionDAO {

    int insert(Transaction t);

    /** Updates category, type, amount, date and description of the row with this id and user. False if not found. */
    boolean update(Transaction t);

    boolean delete(int userId, int id);

    Optional<Transaction> findById(int userId, int id);

    /** Newest first. */
    List<Transaction> search(int userId, TransactionFilter filter);

    /** Sum of amounts of one type between the inclusive dates (either bound may be null). Never null; scale 2. */
    BigDecimal sum(int userId, TransactionType type, LocalDate from, LocalDate to);

    /** Totals per category for one type, largest first. */
    List<CategoryTotal> totalsByCategory(int userId, TransactionType type, LocalDate from, LocalDate to);

    /** Months that have at least one transaction between the dates, oldest first. */
    List<MonthlyTotal> monthlyTotals(int userId, LocalDate from, LocalDate to);
}
