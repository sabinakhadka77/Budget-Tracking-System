package np.edu.semester.budget.dao;

import np.edu.semester.budget.model.Contribution;

import java.util.List;

public interface ContributionDAO {

    int insert(Contribution contribution);

    /** Newest first. */
    List<Contribution> findByGoal(int userId, int goalId);
}
