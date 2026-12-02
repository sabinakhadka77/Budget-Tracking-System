package np.edu.semester.budget.support;

import np.edu.semester.budget.AppContext;
import np.edu.semester.budget.model.Category;
import np.edu.semester.budget.model.TransactionType;
import np.edu.semester.budget.model.User;
import np.edu.semester.budget.util.PasswordUtil;

import java.math.BigDecimal;
import java.time.LocalDate;

/** A fully wired application on in-memory storage, with "today" fixed at 2026-11-01. */
public final class TestEnv {

    public static final char[] PASSWORD = "Passw0rd!".toCharArray();

    public final InMemoryStore store = new InMemoryStore();
    public final MutableClock clock = MutableClock.at(2026, 11, 1);
    public final AppContext ctx = AppContext.of(store.daos(), store.runner(), clock, new PasswordUtil(1000));

    public User register(String email) {
        return ctx.auth().register("Test " + email, email, PASSWORD.clone());
    }

    public Category category(int userId, String name, TransactionType type) {
        return ctx.categories().list(userId, true).stream()
                .filter(c -> c.type() == type && c.name().equalsIgnoreCase(name))
                .findFirst().orElseThrow(() -> new AssertionError("No such category: " + name));
    }

    public int expense(int userId, String categoryName, String amount, LocalDate date) {
        return ctx.transactions().add(userId, TransactionType.EXPENSE,
                category(userId, categoryName, TransactionType.EXPENSE).id(), new BigDecimal(amount), date, "").id();
    }

    public int income(int userId, String categoryName, String amount, LocalDate date) {
        return ctx.transactions().add(userId, TransactionType.INCOME,
                category(userId, categoryName, TransactionType.INCOME).id(), new BigDecimal(amount), date, "").id();
    }

    public static BigDecimal money(String value) {
        return new BigDecimal(value).setScale(2);
    }
}
