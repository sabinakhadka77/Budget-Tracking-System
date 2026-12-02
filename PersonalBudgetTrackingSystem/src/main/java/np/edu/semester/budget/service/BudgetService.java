package np.edu.semester.budget.service;

import np.edu.semester.budget.dao.BudgetDAO;
import np.edu.semester.budget.dao.TransactionDAO;
import np.edu.semester.budget.dao.TransactionRunner;
import np.edu.semester.budget.exception.ValidationException;
import np.edu.semester.budget.model.Budget;
import np.edu.semester.budget.model.BudgetStatus;
import np.edu.semester.budget.model.BudgetUsage;
import np.edu.semester.budget.model.CategoryTotal;
import np.edu.semester.budget.model.TransactionType;
import np.edu.semester.budget.util.MoneyUtil;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The budget alert engine. The thresholds live here, not in a Swing handler, so they can be unit-tested
 * without a database or a screen:
 * <ul>
 *   <li>NORMAL: spent is below 80% of the limit</li>
 *   <li>WARNING: from 80% up to and including 100%</li>
 *   <li>EXCEEDED: above 100%</li>
 * </ul>
 * The overall budget counts all expenses except the Savings category.
 */
public final class BudgetService {

    private static final BigDecimal EIGHTY = new BigDecimal("80");
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final BudgetDAO budgets;
    private final TransactionDAO transactions;
    private final CategoryService categories;
    private final AuditService audit;
    private final TransactionRunner tx;

    public BudgetService(BudgetDAO budgets, TransactionDAO transactions, CategoryService categories,
                         AuditService audit, TransactionRunner tx) {
        this.budgets = budgets;
        this.transactions = transactions;
        this.categories = categories;
        this.audit = audit;
        this.tx = tx;
    }

    /** Pure rule, compared exactly (no rounding): spent*100 against limit*80 and limit*100. */
    public static BudgetStatus classify(BigDecimal spent, BigDecimal limit) {
        if (limit == null || limit.signum() <= 0) {
            throw new IllegalArgumentException("limit must be positive");
        }
        BigDecimal scaledSpent = spent.multiply(HUNDRED);
        if (scaledSpent.compareTo(limit.multiply(HUNDRED)) > 0) {
            return BudgetStatus.EXCEEDED;
        }
        if (scaledSpent.compareTo(limit.multiply(EIGHTY)) >= 0) {
            return BudgetStatus.WARNING;
        }
        return BudgetStatus.NORMAL;
    }

    /** Sets (or replaces) a monthly limit. {@code categoryId == null} sets the overall budget. */
    public void setBudget(int userId, YearMonth month, Integer categoryId, BigDecimal limit) {
        if (month == null) {
            throw new ValidationException("Month is required.");
        }
        BigDecimal clean = MoneyUtil.requireAmount(limit, "Budget limit");
        tx.run(() -> {
            String label = "Overall";
            if (categoryId != null) {
                label = categories.requireUsable(userId, categoryId, TransactionType.EXPENSE).name();
            }
            budgets.save(userId, month.atDay(1), categoryId, clean);
            audit.record(userId, "UPDATE", "budget", categoryId, label + " " + month + " limit " + MoneyUtil.format(clean));
        });
    }

    public void deleteBudget(int userId, int budgetId) {
        tx.run(() -> {
            if (!budgets.delete(userId, budgetId)) {
                throw new ValidationException("That budget was not found.");
            }
            audit.record(userId, "DELETE", "budget", budgetId, null);
        });
    }

    /** Every budget of the month with its spending and status. The overall budget comes first. */
    public List<BudgetUsage> usageForMonth(int userId, YearMonth month) {
        LocalDate from = month.atDay(1);
        LocalDate to = month.atEndOfMonth();
        List<Budget> list = budgets.findForMonth(userId, from);
        if (list.isEmpty()) {
            return List.of();
        }
        List<CategoryTotal> spentByCategory = transactions.totalsByCategory(userId, TransactionType.EXPENSE, from, to);
        Map<Integer, BigDecimal> byCategory = new HashMap<>();
        BigDecimal all = MoneyUtil.ZERO;
        for (CategoryTotal t : spentByCategory) {
            byCategory.put(t.categoryId(), t.total());
            // Money put aside for a savings goal is not spending, so the overall budget ignores it.
            // (A budget set directly on the Savings category still counts it.)
            if (!CategoryService.SAVINGS_CATEGORY.equalsIgnoreCase(t.name())) {
                all = all.add(t.total());
            }
        }
        final BigDecimal allSpent = all;
        return list.stream().map(b -> {
            BigDecimal spent = b.categoryId() == null
                    ? allSpent : byCategory.getOrDefault(b.categoryId(), MoneyUtil.ZERO);
            return new BudgetUsage(b, spent, MoneyUtil.percent(spent, b.limit()), classify(spent, b.limit()));
        }).toList();
    }

    /** Budgets of the expense's month (overall, and for that category) that are at WARNING or EXCEEDED. */
    public List<BudgetUsage> alertsFor(int userId, int categoryId, LocalDate date) {
        return usageForMonth(userId, YearMonth.from(date)).stream()
                .filter(u -> u.budget().categoryId() == null || u.budget().categoryId() == categoryId)
                .filter(u -> u.status() != BudgetStatus.NORMAL)
                .toList();
    }
}
