package np.edu.semester.budget.dao;

import java.util.function.Supplier;

/**
 * Runs a unit of work atomically: everything inside commits together or, if any exception escapes,
 * rolls back together. Calls nest: an inner call simply joins the outer transaction.
 * Services depend on this interface only, so they can be tested without a database.
 */
public interface TransactionRunner {

    <T> T call(Supplier<T> work);

    default void run(Runnable work) {
        call(() -> {
            work.run();
            return null;
        });
    }
}
