package np.edu.semester.budget.dao;

import np.edu.semester.budget.model.RecurringTransaction;

import java.time.LocalDate;
import java.util.List;

/** Every method takes {@code userId} and only ever touches that user's rows. */
public interface RecurringDAO {

    int insert(RecurringTransaction r);

    List<RecurringTransaction> findAll(int userId);

    /** Active items whose next due date is on or before {@code today}. */
    List<RecurringTransaction> findDue(int userId, LocalDate today);

    boolean updateNextDue(int userId, int id, LocalDate nextDue);

    boolean setActive(int userId, int id, boolean active);

    boolean delete(int userId, int id);
}
