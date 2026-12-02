package np.edu.semester.budget.service;

import np.edu.semester.budget.dao.TransactionRunner;
import np.edu.semester.budget.dao.UserDAO;
import np.edu.semester.budget.exception.AuthenticationException;
import np.edu.semester.budget.exception.ValidationException;
import np.edu.semester.budget.model.User;
import np.edu.semester.budget.util.PasswordUtil;
import np.edu.semester.budget.util.Validator;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Registration, login, lockout and profile/password changes.
 * <ul>
 *   <li>The same generic message is returned for an unknown email and for a wrong password, and a dummy hash
 *       is still computed for unknown emails, so an attacker cannot learn which emails are registered.</li>
 *   <li>After {@value #MAX_ATTEMPTS} wrong passwords the account is locked for {@value #LOCK_MINUTES} minutes.</li>
 * </ul>
 */
public final class AuthService {

    public static final int MAX_ATTEMPTS = 5;
    public static final int LOCK_MINUTES = 5;
    static final String GENERIC_FAILURE = "Incorrect email or password.";

    private final UserDAO users;
    private final CategoryService categories;
    private final PasswordUtil passwords;
    private final AuditService audit;
    private final TransactionRunner tx;
    private final Clock clock;
    private volatile String dummyHash;

    public AuthService(UserDAO users, CategoryService categories, PasswordUtil passwords, AuditService audit,
                       TransactionRunner tx, Clock clock) {
        this.users = users;
        this.categories = categories;
        this.passwords = passwords;
        this.audit = audit;
        this.tx = tx;
        this.clock = clock;
    }

    public User register(String fullName, String email, char[] password) {
        String name = Validator.requireText(fullName, "Full name", 100);
        String cleanEmail = Validator.requireEmail(email);
        Validator.requirePassword(password);
        String hash = passwords.hash(password);
        return tx.call(() -> {
            if (users.findByEmail(cleanEmail).isPresent()) {
                throw new ValidationException("An account with that email already exists.");
            }
            int id = users.insert(new User(0, name, cleanEmail, hash, 0, null, null));
            categories.seedDefaults(id);
            audit.record(id, "REGISTER", "user", id, null);
            return new User(id, name, cleanEmail, hash, 0, null, LocalDateTime.now(clock));
        });
    }

    public User login(String email, char[] password) {
        String cleanEmail = email == null ? "" : email.trim().toLowerCase(java.util.Locale.ROOT);
        Optional<User> found = cleanEmail.isEmpty() ? Optional.empty() : users.findByEmail(cleanEmail);
        if (found.isEmpty()) {
            passwords.verify(password, dummy());       // keep timing similar to a real check
            throw new AuthenticationException(GENERIC_FAILURE);
        }
        User user = found.get();
        LocalDateTime now = LocalDateTime.now(clock);
        if (user.lockedUntil() != null && user.lockedUntil().isAfter(now)) {
            long minutes = Math.max(1, Duration.between(now, user.lockedUntil()).plusSeconds(59).toMinutes());
            throw new AuthenticationException("Too many failed attempts. This account is locked; try again in "
                    + minutes + " minute" + (minutes == 1 ? "" : "s") + ".");
        }
        if (passwords.verify(password, user.passwordHash())) {
            if (user.failedAttempts() > 0 || user.lockedUntil() != null) {
                users.updateLoginState(user.id(), 0, null);
            }
            audit.record(user.id(), "LOGIN", "user", user.id(), null);
            return user;
        }
        int attempts = user.failedAttempts() + 1;
        if (attempts >= MAX_ATTEMPTS) {
            users.updateLoginState(user.id(), 0, now.plusMinutes(LOCK_MINUTES));
            throw new AuthenticationException("Too many failed attempts. This account is now locked for "
                    + LOCK_MINUTES + " minutes.");
        }
        users.updateLoginState(user.id(), attempts, null);
        throw new AuthenticationException(GENERIC_FAILURE);
    }

    public User updateProfile(int userId, String fullName, String email) {
        String name = Validator.requireText(fullName, "Full name", 100);
        String cleanEmail = Validator.requireEmail(email);
        return tx.call(() -> {
            User existing = users.findById(userId)
                    .orElseThrow(() -> new ValidationException("Your account was not found."));
            if (users.emailTaken(cleanEmail, userId)) {
                throw new ValidationException("Another account already uses that email.");
            }
            users.updateProfile(userId, name, cleanEmail);
            audit.record(userId, "UPDATE", "user", userId, "Profile updated");
            return existing.withProfile(name, cleanEmail);
        });
    }

    public void changePassword(int userId, char[] currentPassword, char[] newPassword) {
        Validator.requirePassword(newPassword);
        User user = users.findById(userId)
                .orElseThrow(() -> new ValidationException("Your account was not found."));
        if (!passwords.verify(currentPassword, user.passwordHash())) {
            throw new AuthenticationException("The current password is incorrect.");
        }
        String hash = passwords.hash(newPassword);
        tx.run(() -> {
            users.updatePassword(userId, hash);
            audit.record(userId, "UPDATE", "user", userId, "Password changed");
        });
    }

    private String dummy() {
        String h = dummyHash;
        if (h == null) {
            h = passwords.hash("not-a-real-password".toCharArray());
            dummyHash = h;
        }
        return h;
    }
}
