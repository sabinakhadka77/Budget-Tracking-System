package np.edu.semester.budget.model;

import java.time.LocalDate;

/** Search criteria. Any field may be null; {@code limit <= 0} means no limit. */
public record TransactionFilter(LocalDate from, LocalDate to, TransactionType type, Integer categoryId,
                                String text, int limit) {

    public static TransactionFilter all() {
        return new TransactionFilter(null, null, null, null, null, 0);
    }

    public TransactionFilter withLimit(int newLimit) {
        return new TransactionFilter(from, to, type, categoryId, text, newLimit);
    }
}
