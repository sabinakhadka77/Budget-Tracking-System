package np.edu.semester.budget.dao;

import np.edu.semester.budget.model.SavingsGoal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Every method takes {@code userId} and only ever touches that user's rows. */
public interface SavingsGoalDAO {

    int insert(SavingsGoal goal);

    List<SavingsGoal> findAll(int userId);

    Optional<SavingsGoal> findById(int userId, int id);

    /** Same as findById but locks the row until the surrounding transaction ends (SELECT ... FOR UPDATE). */
    Optional<SavingsGoal> findByIdForUpdate(int userId, int id);

    boolean update(int userId, int id, String title, BigDecimal target, LocalDate targetDate);

    boolean updateCurrentAmount(int userId, int id, BigDecimal newAmount);

    boolean delete(int userId, int id);
}
