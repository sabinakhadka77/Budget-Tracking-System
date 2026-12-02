package np.edu.semester.budget.dao;

import np.edu.semester.budget.model.Budget;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Every method takes {@code userId} and only ever touches that user's rows. */
public interface BudgetDAO {

    /** Creates the budget, or replaces the limit if one already exists for (user, month, category). */
    void save(int userId, LocalDate month, Integer categoryId, BigDecimal limit);

    /** Overall budget first, then by category name. */
    List<Budget> findForMonth(int userId, LocalDate month);

    boolean delete(int userId, int id);
}
