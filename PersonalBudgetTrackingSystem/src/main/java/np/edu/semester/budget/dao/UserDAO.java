package np.edu.semester.budget.dao;

import np.edu.semester.budget.model.User;

import java.time.LocalDateTime;
import java.util.Optional;

public interface UserDAO {

    /** Inserts the user and returns the generated id. */
    int insert(User user);

    Optional<User> findByEmail(String email);

    Optional<User> findById(int id);

    /** True if another user (any id except {@code exceptUserId}) already has this email. */
    boolean emailTaken(String email, int exceptUserId);

    void updateProfile(int userId, String fullName, String email);

    void updatePassword(int userId, String passwordHash);

    void updateLoginState(int userId, int failedAttempts, LocalDateTime lockedUntil);
}
