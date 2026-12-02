package np.edu.semester.budget.service;

import np.edu.semester.budget.dao.TransactionDAO;
import np.edu.semester.budget.exception.ValidationException;
import np.edu.semester.budget.model.CategoryTotal;
import np.edu.semester.budget.model.DashboardData;
import np.edu.semester.budget.model.MonthlyTotal;
import np.edu.semester.budget.model.ReportData;
import np.edu.semester.budget.model.Summary;
import np.edu.semester.budget.model.Transaction;
import np.edu.semester.budget.model.TransactionFilter;
import np.edu.semester.budget.model.TransactionType;
import np.edu.semester.budget.util.CsvExporter;
import np.edu.semester.budget.util.MoneyUtil;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds report figures as plain data objects (the UI only renders them) and writes the CSV export.
 * The charts on the dashboard and reports tabs reuse these same results, so the UI runs no queries of its own.
 */
public final class ReportService {

    private final TransactionDAO transactions;
    private final BudgetService budgets;
    private final Clock clock;

    public ReportService(TransactionDAO transactions, BudgetService budgets, Clock clock) {
        this.transactions = transactions;
        this.budgets = budgets;
        this.clock = clock;
    }

    public Summary summary(int userId, LocalDate from, LocalDate to) {
        return new Summary(transactions.sum(userId, TransactionType.INCOME, from, to),
                transactions.sum(userId, TransactionType.EXPENSE, from, to));
    }

    public List<CategoryTotal> breakdown(int userId, TransactionType type, LocalDate from, LocalDate to) {
        return transactions.totalsByCategory(userId, type, from, to);
    }

    /** The last {@code months} months ending at {@code end}, oldest first; months without data are zero. */
    public List<MonthlyTotal> trend(int userId, YearMonth end, int months) {
        if (months < 1 || months > 24) {
            throw new ValidationException("Trend length must be between 1 and 24 months.");
        }
        YearMonth start = end.minusMonths(months - 1L);
        Map<YearMonth, MonthlyTotal> found = new HashMap<>();
        for (MonthlyTotal m : transactions.monthlyTotals(userId, start.atDay(1), end.atEndOfMonth())) {
            found.put(m.month(), m);
        }
        List<MonthlyTotal> out = new ArrayList<>();
        for (int i = 0; i < months; i++) {
            YearMonth m = start.plusMonths(i);
            out.add(found.getOrDefault(m, new MonthlyTotal(m, MoneyUtil.ZERO, MoneyUtil.ZERO)));
        }
        return out;
    }

    /** Matching rows plus totals calculated from exactly those rows, so the screen and the CSV always agree. */
    public ReportData report(int userId, TransactionFilter filter) {
        if (filter.from() != null && filter.to() != null && filter.from().isAfter(filter.to())) {
            throw new ValidationException("The 'from' date must not be after the 'to' date.");
        }
        List<Transaction> rows = transactions.search(userId, filter.withLimit(0));
        BigDecimal income = MoneyUtil.ZERO;
        BigDecimal expense = MoneyUtil.ZERO;
        for (Transaction t : rows) {
            if (t.type() == TransactionType.INCOME) {
                income = income.add(t.amount());
            } else {
                expense = expense.add(t.amount());
            }
        }
        return new ReportData(rows, new Summary(income, expense));
    }

    public DashboardData dashboard(int userId) {
        LocalDate today = LocalDate.now(clock);
        YearMonth month = YearMonth.from(today);
        return new DashboardData(month,
                summary(userId, null, null),
                summary(userId, month.atDay(1), month.atEndOfMonth()),
                budgets.usageForMonth(userId, month),
                transactions.search(userId, TransactionFilter.all().withLimit(8)),
                breakdown(userId, TransactionType.EXPENSE, month.atDay(1), month.atEndOfMonth()),
                trend(userId, month, 6));
    }

    /** Writes the report rows plus a totals block to a CSV file. */
    public void exportCsv(ReportData data, Path file) {
        List<List<String>> rows = new ArrayList<>();
        for (Transaction t : data.rows()) {
            rows.add(List.of(t.date().toString(), t.type().label(), t.categoryName(), t.amount().toPlainString(),
                    t.description()));
        }
        rows.add(List.of("", "", "", "", ""));
        rows.add(List.of("", "Total income", "", data.summary().income().toPlainString(), ""));
        rows.add(List.of("", "Total expense", "", data.summary().expense().toPlainString(), ""));
        rows.add(List.of("", "Net balance", "", data.summary().balance().toPlainString(), ""));
        CsvExporter.write(file, List.of("Date", "Type", "Category", "Amount", "Description"), rows);
    }
}
