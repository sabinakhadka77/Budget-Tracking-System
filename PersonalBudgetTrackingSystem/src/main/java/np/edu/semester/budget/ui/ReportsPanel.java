package np.edu.semester.budget.ui;

import np.edu.semester.budget.AppContext;
import np.edu.semester.budget.model.Category;
import np.edu.semester.budget.model.CategoryTotal;
import np.edu.semester.budget.model.MonthlyTotal;
import np.edu.semester.budget.model.ReportData;
import np.edu.semester.budget.model.Transaction;
import np.edu.semester.budget.model.TransactionFilter;
import np.edu.semester.budget.model.TransactionType;
import np.edu.semester.budget.ui.chart.BarChart;
import np.edu.semester.budget.ui.chart.PieChart;
import np.edu.semester.budget.util.MoneyUtil;
import np.edu.semester.budget.util.Validator;

import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextField;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.io.File;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/** Filter by date, month, type and category; see totals and charts; export the same rows to CSV. */
final class ReportsPanel extends TabPanel {

    private static final String ALL_TYPES = "All types";
    private static final String ALL_CATEGORIES = "All categories";

    private record Loaded(List<Category> categories, ReportData data, List<CategoryTotal> breakdown,
                          List<MonthlyTotal> trend) {
    }

    private final JTextField from = new JTextField(9);
    private final JTextField to = new JTextField(9);
    private final JTextField month = new JTextField(7);
    private final JComboBox<Object> type = new JComboBox<>(new Object[]{ALL_TYPES, TransactionType.INCOME, TransactionType.EXPENSE});
    private final JComboBox<Object> category = new JComboBox<>();
    private final JLabel totals = new JLabel(" ");
    private final RowTable<Transaction> table = new RowTable<>(List.of(
            RowTable.Column.left("Date", t -> t.date().toString()),
            RowTable.Column.left("Type", t -> t.type().label()),
            RowTable.Column.left("Category", Transaction::categoryName),
            RowTable.Column.right("Amount", t -> MoneyUtil.format(t.amount())),
            RowTable.Column.left("Description", Transaction::description)));
    private final PieChart pie = new PieChart();
    private final BarChart bars = new BarChart();
    private List<Category> categories = List.of();
    private ReportData current;
    private boolean updating;

    ReportsPanel(AppContext ctx) {
        super(ctx);
        JPanel head = new JPanel(new BorderLayout(0, 8));
        head.add(Ui.title("Reports"), BorderLayout.NORTH);
        JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        month.setToolTipText("yyyy-MM: fills the from/to dates for that month");
        filters.add(new JLabel("Month"));
        filters.add(month);
        filters.add(Ui.button("Use month", this::useMonth));
        filters.add(new JLabel("From"));
        filters.add(from);
        filters.add(new JLabel("To"));
        filters.add(to);
        filters.add(type);
        filters.add(category);
        filters.add(Ui.button("Generate", this::refresh));
        filters.add(Ui.button("Export CSV…", this::export));
        head.add(filters, BorderLayout.CENTER);
        add(head, BorderLayout.NORTH);

        table.setForegroundRule((t, col) -> col == 3 ? (t.type() == TransactionType.EXPENSE ? Ui.BAD : Ui.GOOD) : null);
        table.setColumnWidths(90, 80, 140, 120, 300);
        JPanel charts = new JPanel(new GridLayout(1, 2, 12, 0));
        charts.add(DashboardPanel.titled("Spending by category (selected period)", pie));
        charts.add(DashboardPanel.titled("Income vs expense, last 6 months", bars));
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, new JScrollPane(table), charts);
        split.setResizeWeight(0.55);
        add(split, BorderLayout.CENTER);

        totals.setFont(totals.getFont().deriveFont(java.awt.Font.BOLD, 14f));
        add(totals, BorderLayout.SOUTH);

        type.addActionListener(e -> {
            if (!updating) {
                fillCategories();
            }
        });
    }

    @Override
    void refresh() {
        TransactionFilter filter;
        try {
            filter = readFilter();
        } catch (RuntimeException e) {
            Ui.error(this, e);
            return;
        }
        int u = uid();
        Ui.background(this, () -> new Loaded(ctx.categories().list(u, true),
                ctx.reports().report(u, filter),
                ctx.reports().breakdown(u, TransactionType.EXPENSE, filter.from(), filter.to()),
                ctx.reports().trend(u, YearMonth.now(ctx.clock()), 6)), loaded -> {
            categories = loaded.categories();
            fillCategories();
            current = loaded.data();
            table.setRows(loaded.data().rows());
            pie.setData(loaded.breakdown());
            bars.setData(loaded.trend());
            var s = loaded.data().summary();
            totals.setText("  " + loaded.data().rows().size() + " rows   |   Income " + MoneyUtil.format(s.income())
                    + "   |   Expense " + MoneyUtil.format(s.expense()) + "   |   Net " + MoneyUtil.format(s.balance()));
        });
    }

    private TransactionFilter readFilter() {
        LocalDate f = Validator.parseDate(from.getText(), "From date", true);
        LocalDate t = Validator.parseDate(to.getText(), "To date", true);
        TransactionType ty = type.getSelectedItem() instanceof TransactionType tt ? tt : null;
        Integer cat = category.getSelectedItem() instanceof Category c ? c.id() : null;
        return new TransactionFilter(f, t, ty, cat, null, 0);
    }

    private void useMonth() {
        try {
            YearMonth m = YearMonth.parse(month.getText().trim());
            from.setText(m.atDay(1).toString());
            to.setText(m.atEndOfMonth().toString());
            refresh();
        } catch (java.time.format.DateTimeParseException e) {
            Ui.error(this, new np.edu.semester.budget.exception.ValidationException("Enter the month as yyyy-MM, for example 2026-11."));
        }
    }

    private void fillCategories() {
        Object keep = category.getSelectedItem();
        TransactionType ty = type.getSelectedItem() instanceof TransactionType tt ? tt : null;
        updating = true;
        category.removeAllItems();
        category.addItem(ALL_CATEGORIES);
        for (Category c : categories) {
            if (ty == null || c.type() == ty) {
                category.addItem(c);
            }
        }
        if (keep != null) {
            category.setSelectedItem(keep);
        }
        updating = false;
    }

    private void export() {
        if (current == null || current.rows().isEmpty()) {
            Ui.info(this, "Export", "Generate a report with at least one row first.");
            return;
        }
        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("CSV files (*.csv)", "csv"));
        chooser.setSelectedFile(new File("budget-report-" + LocalDate.now(ctx.clock()) + ".csv"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File file = chooser.getSelectedFile();
        if (!file.getName().toLowerCase().endsWith(".csv")) {
            file = new File(file.getParentFile(), file.getName() + ".csv");
        }
        if (file.exists() && !Ui.confirm(this, "Replace file", file.getName() + " already exists. Replace it?")) {
            return;
        }
        ReportData data = current;
        File target = file;
        Ui.background(this, () -> {
            ctx.reports().exportCsv(data, target.toPath());
            return target;
        }, saved -> Ui.info(this, "Export complete", "Saved " + data.rows().size() + " rows to " + saved.getAbsolutePath()));
    }
}
