package np.edu.semester.budget.exception;

/** Input or business-rule violation. The message is safe to show to the user. */
public class ValidationException extends RuntimeException {
    public ValidationException(String message) {
        super(message);
    }
}
