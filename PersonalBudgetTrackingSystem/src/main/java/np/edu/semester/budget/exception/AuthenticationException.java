package np.edu.semester.budget.exception;

/** Login failure, lockout or wrong current password. The message is safe to show to the user. */
public class AuthenticationException extends RuntimeException {
    public AuthenticationException(String message) {
        super(message);
    }
}
