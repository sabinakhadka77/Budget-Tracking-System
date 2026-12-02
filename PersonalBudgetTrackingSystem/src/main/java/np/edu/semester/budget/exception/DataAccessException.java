package np.edu.semester.budget.exception;

/**
 * A database or configuration failure. The message is a friendly sentence for the user;
 * the technical cause is attached (and logged) but never shown in a dialog.
 */
public class DataAccessException extends RuntimeException {
    private final boolean duplicate;

    public DataAccessException(String userMessage) {
        this(userMessage, null, false);
    }

    public DataAccessException(String userMessage, Throwable cause) {
        this(userMessage, cause, false);
    }

    public DataAccessException(String userMessage, Throwable cause, boolean duplicate) {
        super(userMessage, cause);
        this.duplicate = duplicate;
    }

    /** True when the failure was a unique-key violation. */
    public boolean isDuplicate() {
        return duplicate;
    }
}
