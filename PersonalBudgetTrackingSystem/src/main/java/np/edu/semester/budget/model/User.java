package np.edu.semester.budget.model;

import java.time.LocalDateTime;

public record User(int id, String fullName, String email, String passwordHash,
                   int failedAttempts, LocalDateTime lockedUntil, LocalDateTime createdAt) {

    /** Copy without the password hash, for holding in the session. */
    public User withoutSecret() {
        return new User(id, fullName, email, "", failedAttempts, lockedUntil, createdAt);
    }

    public User withProfile(String newName, String newEmail) {
        return new User(id, newName, newEmail, passwordHash, failedAttempts, lockedUntil, createdAt);
    }
}
