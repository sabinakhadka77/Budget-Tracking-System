package np.edu.semester.budget.service;

import np.edu.semester.budget.dao.ContributionDAO;
import np.edu.semester.budget.dao.SavingsGoalDAO;
import np.edu.semester.budget.dao.TransactionDAO;
import np.edu.semester.budget.dao.TransactionRunner;
import np.edu.semester.budget.exception.ValidationException;
import np.edu.semester.budget.model.Category;
import np.edu.semester.budget.model.Contribution;
import np.edu.semester.budget.model.GoalProgress;
import np.edu.semester.budget.model.SavingsGoal;
import np.edu.semester.budget.model.Transaction;
import np.edu.semester.budget.model.TransactionType;
import np.edu.semester.budget.util.MoneyUtil;
import np.edu.semester.budget.util.Validator;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/**
 * Savings goals. A contribution is one atomic operation across three tables: it locks the goal row,
 * records the contribution, raises {@code current_amount}, and (optionally) records a linked expense in the
 * "Savings" category. If any step fails, none of them is saved.
 */
public final class SavingsGoalService {

    private final SavingsGoalDAO goals;
    private final ContributionDAO contributions;
    private final TransactionDAO transactions;
    private final CategoryService categories;
    private final AuditService audit;
    private final TransactionRunner tx;
    private final Clock clock;

    public SavingsGoalService(SavingsGoalDAO goals, ContributionDAO contributions, TransactionDAO transactions,
                              CategoryService categories, AuditService audit, TransactionRunner tx, Clock clock) {
        this.goals = goals;
        this.contributions = contributions;
        this.transactions = transactions;
        this.categories = categories;
        this.audit = audit;
        this.tx = tx;
        this.clock = clock;
    }

    public SavingsGoal create(int userId, String title, BigDecimal target, LocalDate targetDate) {
        String cleanTitle = Validator.requireText(title, "Goal title", 100);
        BigDecimal cleanTarget = MoneyUtil.requireAmount(target, "Target amount");
        checkTargetDate(targetDate);
        return tx.call(() -> {
            int id = goals.insert(new SavingsGoal(0, userId, cleanTitle, cleanTarget, MoneyUtil.ZERO, targetDate));
            audit.record(userId, "CREATE", "goal", id, cleanTitle + " target " + MoneyUtil.format(cleanTarget));
            return new SavingsGoal(id, userId, cleanTitle, cleanTarget, MoneyUtil.ZERO, targetDate);
        });
    }

    public void update(int userId, int goalId, String title, BigDecimal target, LocalDate targetDate) {
        String cleanTitle = Validator.requireText(title, "Goal title", 100);
        BigDecimal cleanTarget = MoneyUtil.requireAmount(target, "Target amount");
        checkTargetDate(targetDate);
        tx.run(() -> {
            SavingsGoal g = require(userId, goalId);
            if (cleanTarget.compareTo(g.current()) < 0) {
                throw new ValidationException("The target cannot be lower than the " + MoneyUtil.format(g.current())
                        + " already saved.");
            }
            goals.update(userId, goalId, cleanTitle, cleanTarget, targetDate);
            audit.record(userId, "UPDATE", "goal", goalId, cleanTitle);
        });
    }

    /** Deletes the goal and its contribution history. Expenses already recorded for it are kept. */
    public void delete(int userId, int goalId) {
        tx.run(() -> {
            SavingsGoal g = require(userId, goalId);
            goals.delete(userId, goalId);
            audit.record(userId, "DELETE", "goal", goalId, g.title());
        });
    }

    public List<GoalProgress> listProgress(int userId) {
        return goals.findAll(userId).stream().map(SavingsGoalService::progressOf).toList();
    }

    public List<Contribution> history(int userId, int goalId) {
        require(userId, goalId);
        return contributions.findByGoal(userId, goalId);
    }

    /**
     * Adds money to a goal atomically.
     *
     * @param recordAsExpense also create an expense in the "Savings" category dated {@code date}
     */
    public GoalProgress contribute(int userId, int goalId, BigDecimal amount, LocalDate date,
                                   boolean recordAsExpense) {
        BigDecimal clean = MoneyUtil.requireAmount(amount, "Contribution");
        Validator.requireDate(date, "Date");
        if (date.isAfter(LocalDate.now(clock))) {
            throw new ValidationException("The date cannot be in the future.");
        }
        return tx.call(() -> {
            SavingsGoal goal = goals.findByIdForUpdate(userId, goalId)
                    .orElseThrow(() -> new ValidationException("That savings goal was not found."));
            BigDecimal remaining = goal.target().subtract(goal.current());
            if (remaining.signum() <= 0) {
                throw new ValidationException("This goal has already been reached.");
            }
            if (clean.compareTo(remaining) > 0) {
                throw new ValidationException("That is more than the " + MoneyUtil.format(remaining)
                        + " still needed for this goal.");
            }
            int contributionId = contributions.insert(new Contribution(0, goalId, userId, clean, date));
            BigDecimal newAmount = MoneyUtil.scale(goal.current().add(clean));
            if (!goals.updateCurrentAmount(userId, goalId, newAmount)) {
                throw new ValidationException("That savings goal was not found.");
            }
            if (recordAsExpense) {
                Category savings = categories.savingsCategory(userId);
                transactions.insert(new Transaction(0, userId, savings.id(), savings.name(),
                        TransactionType.EXPENSE, clean, date, "Savings goal: " + goal.title(), contributionId));
            }
            audit.record(userId, "CREATE", "contribution", contributionId,
                    goal.title() + " " + MoneyUtil.format(clean) + (recordAsExpense ? " (with expense)" : ""));
            return progressOf(new SavingsGoal(goal.id(), userId, goal.title(), goal.target(), newAmount,
                    goal.targetDate()));
        });
    }

    static GoalProgress progressOf(SavingsGoal g) {
        BigDecimal percent = MoneyUtil.percent(g.current(), g.target());
        BigDecimal remaining = g.target().subtract(g.current()).max(MoneyUtil.ZERO);
        return new GoalProgress(g, percent, MoneyUtil.scale(remaining), g.current().compareTo(g.target()) >= 0);
    }

    private SavingsGoal require(int userId, int goalId) {
        return goals.findById(userId, goalId)
                .orElseThrow(() -> new ValidationException("That savings goal was not found."));
    }

    private void checkTargetDate(LocalDate targetDate) {
        if (targetDate != null) {
            Validator.requireDate(targetDate, "Target date");
        }
    }
}
