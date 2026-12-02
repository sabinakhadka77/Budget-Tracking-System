package np.edu.semester.budget.support;

import np.edu.semester.budget.dao.AuditDAO;
import np.edu.semester.budget.dao.BudgetDAO;
import np.edu.semester.budget.dao.CategoryDAO;
import np.edu.semester.budget.dao.ContributionDAO;
import np.edu.semester.budget.dao.DaoSet;
import np.edu.semester.budget.dao.RecurringDAO;
import np.edu.semester.budget.dao.SavingsGoalDAO;
import np.edu.semester.budget.dao.TransactionDAO;
import np.edu.semester.budget.dao.TransactionRunner;
import np.edu.semester.budget.dao.UserDAO;
import np.edu.semester.budget.exception.DataAccessException;
import np.edu.semester.budget.model.AuditEntry;
import np.edu.semester.budget.model.Budget;
import np.edu.semester.budget.model.Category;
import np.edu.semester.budget.model.CategoryTotal;
import np.edu.semester.budget.model.Contribution;
import np.edu.semester.budget.model.MonthlyTotal;
import np.edu.semester.budget.model.RecurringTransaction;
import np.edu.semester.budget.model.SavingsGoal;
import np.edu.semester.budget.model.Transaction;
import np.edu.semester.budget.model.TransactionFilter;
import np.edu.semester.budget.model.TransactionType;
import np.edu.semester.budget.model.User;
import np.edu.semester.budget.util.MoneyUtil;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Supplier;

/**
 * In-memory implementation of every DAO, used to unit-test the services without a database.
 * It mimics the real database where it matters for the rules under test: ownership filtering,
 * case-insensitive unique category names, RESTRICT on deleting a used category, cascades from a deleted
 * goal, and rollback (the runner snapshots all data and restores it if an exception escapes).
 */
public final class InMemoryStore {

    private Map<Integer, User> users = new LinkedHashMap<>();
    private Map<Integer, Category> categories = new LinkedHashMap<>();
    private Map<Integer, Transaction> transactions = new LinkedHashMap<>();
    private Map<Integer, Budget> budgets = new LinkedHashMap<>();
    private Map<Integer, SavingsGoal> goals = new LinkedHashMap<>();
    private Map<Integer, Contribution> contributions = new LinkedHashMap<>();
    private Map<Integer, RecurringTransaction> recurring = new LinkedHashMap<>();
    private List<AuditEntry> audit = new ArrayList<>();
    private int nextId = 1;
    private long nextAuditId = 1;

    /** Test hook: runs before every transaction insert, e.g. to simulate a database failure. */
    public Runnable beforeTransactionInsert = () -> {
    };
    public int commits;
    public int rollbacks;

    // ------------------------------------------------------------ access for assertions

    public List<AuditEntry> auditEntries() {
        return List.copyOf(audit);
    }

    public int transactionCount() {
        return transactions.size();
    }

    public List<Contribution> allContributions() {
        return List.copyOf(contributions.values());
    }

    public Optional<SavingsGoal> goal(int id) {
        return Optional.ofNullable(goals.get(id));
    }

    // ------------------------------------------------------------ wiring

    public DaoSet daos() {
        return new DaoSet(new Users(), new Categories(), new Transactions(), new Budgets(), new Goals(),
                new Contributions(), new Recurring(), new Audit());
    }

    public TransactionRunner runner() {
        return new TransactionRunner() {
            private int depth;

            @Override
            public <T> T call(Supplier<T> work) {
                if (depth > 0) {
                    return work.get();
                }
                Object[] snapshot = snapshot();
                depth++;
                try {
                    T result = work.get();
                    commits++;
                    return result;
                } catch (RuntimeException | Error e) {
                    restore(snapshot);
                    rollbacks++;
                    throw e;
                } finally {
                    depth--;
                }
            }
        };
    }

    private Object[] snapshot() {
        return new Object[]{new LinkedHashMap<>(users), new LinkedHashMap<>(categories),
                new LinkedHashMap<>(transactions), new LinkedHashMap<>(budgets), new LinkedHashMap<>(goals),
                new LinkedHashMap<>(contributions), new LinkedHashMap<>(recurring), new ArrayList<>(audit)};
    }

    @SuppressWarnings("unchecked")
    private void restore(Object[] s) {
        users = (Map<Integer, User>) s[0];
        categories = (Map<Integer, Category>) s[1];
        transactions = (Map<Integer, Transaction>) s[2];
        budgets = (Map<Integer, Budget>) s[3];
        goals = (Map<Integer, SavingsGoal>) s[4];
        contributions = (Map<Integer, Contribution>) s[5];
        recurring = (Map<Integer, RecurringTransaction>) s[6];
        audit = (List<AuditEntry>) s[7];
    }

    private String categoryName(int categoryId) {
        Category c = categories.get(categoryId);
        return c == null ? "?" : c.name();
    }

    private Transaction resolved(Transaction t) {
        return new Transaction(t.id(), t.userId(), t.categoryId(), categoryName(t.categoryId()), t.type(),
                t.amount(), t.date(), t.description(), t.contributionId());
    }

    // ------------------------------------------------------------ DAOs

    private final class Users implements UserDAO {
        @Override
        public int insert(User u) {
            int id = nextId++;
            users.put(id, new User(id, u.fullName(), u.email(), u.passwordHash(), 0, null,
                    LocalDateTime.of(2026, 1, 1, 0, 0)));
            return id;
        }

        @Override
        public Optional<User> findByEmail(String email) {
            return users.values().stream().filter(u -> u.email().equalsIgnoreCase(email)).findFirst();
        }

        @Override
        public Optional<User> findById(int id) {
            return Optional.ofNullable(users.get(id));
        }

        @Override
        public boolean emailTaken(String email, int exceptUserId) {
            return users.values().stream().anyMatch(u -> u.id() != exceptUserId && u.email().equalsIgnoreCase(email));
        }

        @Override
        public void updateProfile(int userId, String fullName, String email) {
            users.computeIfPresent(userId, (k, u) -> u.withProfile(fullName, email));
        }

        @Override
        public void updatePassword(int userId, String passwordHash) {
            users.computeIfPresent(userId, (k, u) -> new User(u.id(), u.fullName(), u.email(), passwordHash,
                    u.failedAttempts(), u.lockedUntil(), u.createdAt()));
        }

        @Override
        public void updateLoginState(int userId, int failedAttempts, LocalDateTime lockedUntil) {
            users.computeIfPresent(userId, (k, u) -> new User(u.id(), u.fullName(), u.email(), u.passwordHash(),
                    failedAttempts, lockedUntil, u.createdAt()));
        }
    }

    private final class Categories implements CategoryDAO {
        @Override
        public int insert(Category c) {
            boolean duplicate = categories.values().stream().anyMatch(x -> x.userId() == c.userId()
                    && x.type() == c.type() && x.name().equalsIgnoreCase(c.name()));
            if (duplicate) {
                throw new DataAccessException("That record already exists.", null, true);
            }
            int id = nextId++;
            categories.put(id, new Category(id, c.userId(), c.name(), c.type(), c.archived()));
            return id;
        }

        @Override
        public Optional<Category> findById(int userId, int id) {
            return Optional.ofNullable(categories.get(id)).filter(c -> c.userId() == userId);
        }

        @Override
        public Optional<Category> findByNameAndType(int userId, String name, TransactionType type) {
            return categories.values().stream().filter(c -> c.userId() == userId && c.type() == type
                    && c.name().equalsIgnoreCase(name)).findFirst();
        }

        @Override
        public List<Category> findAll(int userId, boolean includeArchived) {
            return categories.values().stream()
                    .filter(c -> c.userId() == userId && (includeArchived || !c.archived()))
                    .sorted(Comparator.comparing(Category::type).thenComparing(c -> c.name().toLowerCase(Locale.ROOT)))
                    .toList();
        }

        @Override
        public boolean update(int userId, int id, String name, boolean archived) {
            Category c = categories.get(id);
            if (c == null || c.userId() != userId) {
                return false;
            }
            categories.put(id, new Category(id, userId, name, c.type(), archived));
            return true;
        }

        @Override
        public boolean delete(int userId, int id) {
            Category c = categories.get(id);
            if (c == null || c.userId() != userId) {
                return false;
            }
            if (countUsage(userId, id) > 0) {
                throw new DataAccessException("A foreign key constraint prevents deleting this category.");
            }
            categories.remove(id);
            return true;
        }

        @Override
        public int countUsage(int userId, int id) {
            long n = transactions.values().stream().filter(t -> t.userId() == userId && t.categoryId() == id).count()
                    + recurring.values().stream().filter(r -> r.userId() == userId && r.categoryId() == id).count()
                    + budgets.values().stream().filter(b -> b.userId() == userId
                    && b.categoryId() != null && b.categoryId() == id).count();
            return (int) n;
        }

        @Override
        public void reassign(int userId, int fromId, int toId) {
            transactions.replaceAll((k, t) -> t.userId() == userId && t.categoryId() == fromId
                    ? new Transaction(t.id(), userId, toId, t.categoryName(), t.type(), t.amount(), t.date(),
                    t.description(), t.contributionId()) : t);
            recurring.replaceAll((k, r) -> r.userId() == userId && r.categoryId() == fromId
                    ? new RecurringTransaction(r.id(), userId, toId, r.categoryName(), r.type(), r.amount(),
                    r.description(), r.frequency(), r.anchorDate(), r.nextDueDate(), r.active()) : r);
            budgets.values().removeIf(b -> b.userId() == userId && b.categoryId() != null && b.categoryId() == fromId);
        }
    }

    private final class Transactions implements TransactionDAO {
        @Override
        public int insert(Transaction t) {
            beforeTransactionInsert.run();
            int id = nextId++;
            transactions.put(id, new Transaction(id, t.userId(), t.categoryId(), t.categoryName(), t.type(),
                    t.amount(), t.date(), t.description(), t.contributionId()));
            return id;
        }

        @Override
        public boolean update(Transaction t) {
            Transaction old = transactions.get(t.id());
            if (old == null || old.userId() != t.userId()) {
                return false;
            }
            transactions.put(t.id(), new Transaction(t.id(), t.userId(), t.categoryId(), t.categoryName(),
                    t.type(), t.amount(), t.date(), t.description(), old.contributionId()));
            return true;
        }

        @Override
        public boolean delete(int userId, int id) {
            Transaction t = transactions.get(id);
            if (t == null || t.userId() != userId) {
                return false;
            }
            transactions.remove(id);
            return true;
        }

        @Override
        public Optional<Transaction> findById(int userId, int id) {
            return Optional.ofNullable(transactions.get(id)).filter(t -> t.userId() == userId)
                    .map(InMemoryStore.this::resolved);
        }

        @Override
        public List<Transaction> search(int userId, TransactionFilter f) {
            String needle = f.text() == null ? "" : f.text().trim().toLowerCase(Locale.ROOT);
            List<Transaction> rows = transactions.values().stream()
                    .filter(t -> t.userId() == userId)
                    .map(InMemoryStore.this::resolved)
                    .filter(t -> f.from() == null || !t.date().isBefore(f.from()))
                    .filter(t -> f.to() == null || !t.date().isAfter(f.to()))
                    .filter(t -> f.type() == null || t.type() == f.type())
                    .filter(t -> f.categoryId() == null || t.categoryId() == f.categoryId())
                    .filter(t -> needle.isEmpty() || t.description().toLowerCase(Locale.ROOT).contains(needle)
                            || t.categoryName().toLowerCase(Locale.ROOT).contains(needle))
                    .sorted(Comparator.comparing(Transaction::date).thenComparing(Transaction::id).reversed())
                    .toList();
            return f.limit() > 0 && rows.size() > f.limit() ? rows.subList(0, f.limit()) : rows;
        }

        private List<Transaction> within(int userId, TransactionType type, LocalDate from, LocalDate to) {
            return transactions.values().stream()
                    .filter(t -> t.userId() == userId && t.type() == type)
                    .filter(t -> from == null || !t.date().isBefore(from))
                    .filter(t -> to == null || !t.date().isAfter(to))
                    .toList();
        }

        @Override
        public BigDecimal sum(int userId, TransactionType type, LocalDate from, LocalDate to) {
            BigDecimal total = MoneyUtil.ZERO;
            for (Transaction t : within(userId, type, from, to)) {
                total = total.add(t.amount());
            }
            return total;
        }

        @Override
        public List<CategoryTotal> totalsByCategory(int userId, TransactionType type, LocalDate from, LocalDate to) {
            Map<Integer, BigDecimal> totals = new LinkedHashMap<>();
            for (Transaction t : within(userId, type, from, to)) {
                totals.merge(t.categoryId(), t.amount(), BigDecimal::add);
            }
            return totals.entrySet().stream()
                    .map(e -> new CategoryTotal(e.getKey(), categoryName(e.getKey()), e.getValue()))
                    .sorted(Comparator.comparing(CategoryTotal::total).reversed())
                    .toList();
        }

        @Override
        public List<MonthlyTotal> monthlyTotals(int userId, LocalDate from, LocalDate to) {
            Map<YearMonth, BigDecimal[]> byMonth = new TreeMap<>();
            for (Transaction t : transactions.values()) {
                if (t.userId() != userId || (from != null && t.date().isBefore(from))
                        || (to != null && t.date().isAfter(to))) {
                    continue;
                }
                BigDecimal[] pair = byMonth.computeIfAbsent(YearMonth.from(t.date()),
                        k -> new BigDecimal[]{MoneyUtil.ZERO, MoneyUtil.ZERO});
                int index = t.type() == TransactionType.INCOME ? 0 : 1;
                pair[index] = pair[index].add(t.amount());
            }
            List<MonthlyTotal> out = new ArrayList<>();
            byMonth.forEach((m, p) -> out.add(new MonthlyTotal(m, p[0], p[1])));
            return out;
        }
    }

    private final class Budgets implements BudgetDAO {
        @Override
        public void save(int userId, LocalDate month, Integer categoryId, BigDecimal limit) {
            Optional<Budget> existing = budgets.values().stream()
                    .filter(b -> b.userId() == userId && b.month().equals(month)
                            && java.util.Objects.equals(b.categoryId(), categoryId))
                    .findFirst();
            int id = existing.map(Budget::id).orElseGet(() -> nextId++);
            budgets.put(id, new Budget(id, userId, month, categoryId, null, limit));
        }

        @Override
        public List<Budget> findForMonth(int userId, LocalDate month) {
            return budgets.values().stream()
                    .filter(b -> b.userId() == userId && b.month().equals(month))
                    .map(b -> new Budget(b.id(), b.userId(), b.month(), b.categoryId(),
                            b.categoryId() == null ? null : categoryName(b.categoryId()), b.limit()))
                    .sorted(Comparator.comparing((Budget b) -> b.categoryId() != null)
                            .thenComparing(b -> b.categoryName() == null ? "" : b.categoryName()))
                    .toList();
        }

        @Override
        public boolean delete(int userId, int id) {
            Budget b = budgets.get(id);
            if (b == null || b.userId() != userId) {
                return false;
            }
            budgets.remove(id);
            return true;
        }
    }

    private final class Goals implements SavingsGoalDAO {
        @Override
        public int insert(SavingsGoal g) {
            int id = nextId++;
            goals.put(id, new SavingsGoal(id, g.userId(), g.title(), g.target(), g.current(), g.targetDate()));
            return id;
        }

        @Override
        public List<SavingsGoal> findAll(int userId) {
            return goals.values().stream().filter(g -> g.userId() == userId)
                    .sorted(Comparator.comparing(SavingsGoal::title)).toList();
        }

        @Override
        public Optional<SavingsGoal> findById(int userId, int id) {
            return Optional.ofNullable(goals.get(id)).filter(g -> g.userId() == userId);
        }

        @Override
        public Optional<SavingsGoal> findByIdForUpdate(int userId, int id) {
            return findById(userId, id);
        }

        @Override
        public boolean update(int userId, int id, String title, BigDecimal target, LocalDate targetDate) {
            SavingsGoal g = goals.get(id);
            if (g == null || g.userId() != userId) {
                return false;
            }
            goals.put(id, new SavingsGoal(id, userId, title, target, g.current(), targetDate));
            return true;
        }

        @Override
        public boolean updateCurrentAmount(int userId, int id, BigDecimal newAmount) {
            SavingsGoal g = goals.get(id);
            if (g == null || g.userId() != userId) {
                return false;
            }
            goals.put(id, new SavingsGoal(id, userId, g.title(), g.target(), newAmount, g.targetDate()));
            return true;
        }

        @Override
        public boolean delete(int userId, int id) {
            SavingsGoal g = goals.get(id);
            if (g == null || g.userId() != userId) {
                return false;
            }
            goals.remove(id);
            // ON DELETE CASCADE for contributions, ON DELETE SET NULL for the linked expenses
            List<Integer> removed = contributions.values().stream().filter(c -> c.goalId() == id)
                    .map(Contribution::id).toList();
            contributions.keySet().removeAll(removed);
            transactions.replaceAll((k, t) -> t.contributionId() != null && removed.contains(t.contributionId())
                    ? new Transaction(t.id(), t.userId(), t.categoryId(), t.categoryName(), t.type(), t.amount(),
                    t.date(), t.description(), null) : t);
            return true;
        }
    }

    private final class Contributions implements ContributionDAO {
        @Override
        public int insert(Contribution k) {
            int id = nextId++;
            contributions.put(id, new Contribution(id, k.goalId(), k.userId(), k.amount(), k.date()));
            return id;
        }

        @Override
        public List<Contribution> findByGoal(int userId, int goalId) {
            return contributions.values().stream().filter(c -> c.userId() == userId && c.goalId() == goalId)
                    .sorted(Comparator.comparing(Contribution::date).thenComparing(Contribution::id).reversed())
                    .toList();
        }
    }

    private final class Recurring implements RecurringDAO {
        @Override
        public int insert(RecurringTransaction r) {
            int id = nextId++;
            recurring.put(id, new RecurringTransaction(id, r.userId(), r.categoryId(), r.categoryName(), r.type(),
                    r.amount(), r.description(), r.frequency(), r.anchorDate(), r.nextDueDate(), r.active()));
            return id;
        }

        private RecurringTransaction resolve(RecurringTransaction r) {
            return new RecurringTransaction(r.id(), r.userId(), r.categoryId(), categoryName(r.categoryId()),
                    r.type(), r.amount(), r.description(), r.frequency(), r.anchorDate(), r.nextDueDate(),
                    r.active());
        }

        @Override
        public List<RecurringTransaction> findAll(int userId) {
            return recurring.values().stream().filter(r -> r.userId() == userId).map(this::resolve)
                    .sorted(Comparator.comparing(RecurringTransaction::nextDueDate)).toList();
        }

        @Override
        public List<RecurringTransaction> findDue(int userId, LocalDate today) {
            return findAll(userId).stream().filter(r -> r.active() && !r.nextDueDate().isAfter(today)).toList();
        }

        private boolean change(int userId, int id, java.util.function.UnaryOperator<RecurringTransaction> op) {
            RecurringTransaction r = recurring.get(id);
            if (r == null || r.userId() != userId) {
                return false;
            }
            recurring.put(id, op.apply(r));
            return true;
        }

        @Override
        public boolean updateNextDue(int userId, int id, LocalDate nextDue) {
            return change(userId, id, r -> new RecurringTransaction(r.id(), r.userId(), r.categoryId(),
                    r.categoryName(), r.type(), r.amount(), r.description(), r.frequency(), r.anchorDate(),
                    nextDue, r.active()));
        }

        @Override
        public boolean setActive(int userId, int id, boolean active) {
            return change(userId, id, r -> new RecurringTransaction(r.id(), r.userId(), r.categoryId(),
                    r.categoryName(), r.type(), r.amount(), r.description(), r.frequency(), r.anchorDate(),
                    r.nextDueDate(), active));
        }

        @Override
        public boolean delete(int userId, int id) {
            RecurringTransaction r = recurring.get(id);
            if (r == null || r.userId() != userId) {
                return false;
            }
            recurring.remove(id);
            return true;
        }
    }

    private final class Audit implements AuditDAO {
        @Override
        public void insert(AuditEntry e) {
            audit.add(new AuditEntry(nextAuditId++, e.userId(), e.action(), e.entity(), e.entityId(), e.details(),
                    e.createdAt()));
        }

        @Override
        public List<AuditEntry> findRecent(int userId, int limit) {
            List<AuditEntry> mine = new ArrayList<>(audit.stream().filter(a -> a.userId() == userId).toList());
            java.util.Collections.reverse(mine);
            return mine.size() > limit ? mine.subList(0, limit) : mine;
        }
    }
}
