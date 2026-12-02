package np.edu.semester.budget.service;

import np.edu.semester.budget.exception.ValidationException;
import np.edu.semester.budget.model.CategoryTotal;
import np.edu.semester.budget.model.DashboardData;
import np.edu.semester.budget.model.MonthlyTotal;
import np.edu.semester.budget.model.ReportData;
import np.edu.semester.budget.model.TransactionFilter;
import np.edu.semester.budget.model.TransactionType;
import np.edu.semester.budget.model.User;
import np.edu.semester.budget.support.TestEnv;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportServiceTest {

    private TestEnv env;
    private User user;

    @BeforeEach
    void setUp() {
        env = new TestEnv();
        env.clock.advance(java.time.Duration.ofDays(14));   // "today" = 2026-11-15, so test dates are not in the future
        user = env.register("a@example.com");
        env.income(user.id(), "Salary", "5000", LocalDate.of(2026, 11, 1));
        env.expense(user.id(), "Food", "300", LocalDate.of(2026, 11, 2));
        env.expense(user.id(), "Rent", "1200", LocalDate.of(2026, 11, 3));
        env.income(user.id(), "Salary", "4000", LocalDate.of(2026, 10, 1));
        env.expense(user.id(), "Food", "100", LocalDate.of(2026, 10, 15));
    }

    @Test
    void reportTotalsComeFromExactlyTheMatchingRows() {
        ReportData all = env.ctx.reports().report(user.id(), TransactionFilter.all());
        assertEquals(5, all.rows().size());
        assertEquals(TestEnv.money("9000"), all.summary().income());
        assertEquals(TestEnv.money("1600"), all.summary().expense());
        assertEquals(TestEnv.money("7400"), all.summary().balance());

        ReportData nov = env.ctx.reports().report(user.id(),
                new TransactionFilter(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), null, null, null, 25));
        assertEquals(3, nov.rows().size(), "report ignores the row limit");
        assertEquals(TestEnv.money("3500"), nov.summary().balance());

        ReportData food = env.ctx.reports().report(user.id(), new TransactionFilter(null, null, null,
                env.category(user.id(), "Food", TransactionType.EXPENSE).id(), null, 0));
        assertEquals(TestEnv.money("400"), food.summary().expense());
    }

    @Test
    void reportRejectsReversedDates() {
        assertThrows(ValidationException.class, () -> env.ctx.reports().report(user.id(),
                new TransactionFilter(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 11, 1), null, null, null, 0)));
    }

    @Test
    void categoryBreakdownIsLargestFirst() {
        List<CategoryTotal> b = env.ctx.reports().breakdown(user.id(), TransactionType.EXPENSE, null, null);
        assertEquals(List.of("Rent", "Food"), b.stream().map(CategoryTotal::name).toList());
        assertEquals(TestEnv.money("400"), b.get(1).total());
    }

    @Test
    void trendCoversEveryMonthIncludingEmptyOnes() {
        List<MonthlyTotal> t = env.ctx.reports().trend(user.id(), YearMonth.of(2026, 11), 4);
        assertEquals(4, t.size());
        assertEquals(YearMonth.of(2026, 8), t.get(0).month());
        assertEquals(TestEnv.money("0"), t.get(0).income());
        assertEquals(TestEnv.money("4000"), t.get(2).income());
        assertEquals(TestEnv.money("1500"), t.get(3).expense());
        assertThrows(ValidationException.class, () -> env.ctx.reports().trend(user.id(), YearMonth.of(2026, 11), 0));
        assertThrows(ValidationException.class, () -> env.ctx.reports().trend(user.id(), YearMonth.of(2026, 11), 25));
    }

    @Test
    void dashboardCombinesAllTimeAndThisMonth() {
        env.ctx.budgets().setBudget(user.id(), YearMonth.of(2026, 11), null, new BigDecimal("1500"));
        DashboardData d = env.ctx.reports().dashboard(user.id());
        assertEquals(YearMonth.of(2026, 11), d.month());
        assertEquals(TestEnv.money("7400"), d.allTime().balance());
        assertEquals(TestEnv.money("3500"), d.thisMonth().balance());
        assertEquals(1, d.budgets().size());
        assertEquals(5, d.recent().size());
        assertEquals(LocalDate.of(2026, 11, 3), d.recent().get(0).date());
        assertEquals(2, d.expenseBreakdown().size());
        assertEquals(6, d.trend().size());
    }

    @Test
    void reportsNeverIncludeAnotherUsersData() {
        User other = env.register("b@example.com");
        assertEquals(TestEnv.money("0"), env.ctx.reports().summary(other.id(), null, null).income());
        assertTrue(env.ctx.reports().report(other.id(), TransactionFilter.all()).rows().isEmpty());
        assertTrue(env.ctx.reports().breakdown(other.id(), TransactionType.EXPENSE, null, null).isEmpty());
    }

    @Test
    void csvExportMatchesTheReport(@TempDir Path dir) throws IOException {
        env.ctx.transactions().add(user.id(), TransactionType.EXPENSE,
                env.category(user.id(), "Food", TransactionType.EXPENSE).id(), new BigDecimal("5"),
                LocalDate.of(2026, 11, 4), "Tea, \"large\"\nwith =SUM(A1)");
        ReportData data = env.ctx.reports().report(user.id(), TransactionFilter.all());
        Path file = dir.resolve("report.csv");
        env.ctx.reports().exportCsv(data, file);

        String csv = Files.readString(file, StandardCharsets.UTF_8);
        assertTrue(csv.startsWith("﻿Date,Type,Category,Amount,Description\r\n"));
        assertTrue(csv.contains("2026-11-04,Expense,Food,5.00,\"Tea, \"\"large\"\"\nwith =SUM(A1)\"\r\n"));
        assertTrue(csv.contains(",Total income,,9000.00,"));
        assertTrue(csv.contains(",Total expense,,1605.00,"));
        assertTrue(csv.contains(",Net balance,,7395.00,"));
    }
}
