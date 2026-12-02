package np.edu.semester.budget.ui;

import np.edu.semester.budget.AppContext;
import np.edu.semester.budget.model.BudgetUsage;
import np.edu.semester.budget.model.Category;
import np.edu.semester.budget.model.TransactionType;
import np.edu.semester.budget.ui.chart.MeterBar;
import np.edu.semester.budget.util.MoneyUtil;

import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.table.TableCellRenderer;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Monthly limits (overall or per category) with live utilisation and alert status. */
final class BudgetsPanel extends TabPanel {

    private static final String OVERALL = "Overall (excluding savings)";

    private record Loaded(List<BudgetUsage> usage, List<Category> categories) {
    }

    private YearMonth month;
    private final JLabel monthLabel = new JLabel();
    private final RowTable<BudgetUsage> table = new RowTable<>(List.of(
            RowTable.Column.left("Budget", BudgetUsage::label),
            RowTable.Column.right("Limit", u -> MoneyUtil.format(u.budget().limit())),
            RowTable.Column.right("Spent", u -> MoneyUtil.format(u.spent())),
            RowTable.Column.right("Remaining", u -> MoneyUtil.format(u.remaining())),
            RowTable.Column.right("Used", u -> u.percent() + "%"),
            RowTable.Column.left("Status", u -> u.status().toString()),
            RowTable.Column.left("Progress", u -> "")));
    private List<Category> categories = List.of();

    BudgetsPanel(AppContext ctx) {
        super(ctx);
        this.month = YearMonth.now(ctx.clock());
        JPanel head = new JPanel(new BorderLayout());
        head.add(Ui.title("Budgets"), BorderLayout.WEST);
        JPanel nav = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        nav.add(Ui.button("◀", () -> shift(-1)));
        monthLabel.setPreferredSize(new java.awt.Dimension(130, 24));
        monthLabel.setHorizontalAlignment(JLabel.CENTER);
        nav.add(monthLabel);
        nav.add(Ui.button("▶", () -> shift(1)));
        head.add(nav, BorderLayout.EAST);
        add(head, BorderLayout.NORTH);

        table.setForegroundRule((u, col) -> col == 5 || col == 4 ? Ui.statusColor(u.status()) : null);
        table.setColumnWidths(170, 110, 110, 110, 70, 130, 160);
        table.getColumnModel().getColumn(6).setCellRenderer((TableCellRenderer) (t, value, sel, focus, row, col) -> {
            BudgetUsage u = table.getRowCount() > row ? usageAt(row) : null;
            return u == null ? new JLabel() : new MeterBar().set(u.percent(), Ui.statusColor(u.status()));
        });
        add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel south = new JPanel(new BorderLayout());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        buttons.add(Ui.button("Set budget…", this::set));
        buttons.add(Ui.button("Delete", this::delete));
        south.add(buttons, BorderLayout.WEST);
        south.add(Ui.muted("On track below 80% · Approaching limit from 80% to 100% · Limit exceeded above 100%"),
                BorderLayout.SOUTH);
        add(south, BorderLayout.SOUTH);
    }

    private List<BudgetUsage> shown = List.of();

    private BudgetUsage usageAt(int row) {
        return row >= 0 && row < shown.size() ? shown.get(row) : null;
    }

    private void shift(int months) {
        month = month.plusMonths(months);
        refresh();
    }

    @Override
    void refresh() {
        monthLabel.setText(month.getMonth().getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH)
                + " " + month.getYear());
        int u = uid();
        YearMonth m = month;
        Ui.background(this, () -> new Loaded(ctx.budgets().usageForMonth(u, m),
                ctx.categories().listActive(u, TransactionType.EXPENSE)), loaded -> {
            categories = loaded.categories();
            shown = loaded.usage();
            table.setRows(loaded.usage());
        });
    }

    private void set() {
        List<Object> choices = new ArrayList<>();
        choices.add(OVERALL);
        choices.addAll(categories);
        YearMonth m = month;
        new FormDialog<Void>(this, "Set budget for " + m, "Save") {
            private final JComboBox<Object> target = new JComboBox<>(choices.toArray());
            private final JTextField limit = new JTextField(14);

            {
                row("Budget for", target);
                row("Monthly limit (Rs.)", limit);
                note("Setting a budget that already exists replaces its limit.");
            }

            @Override
            protected Supplier<Void> prepare() {
                var amount = MoneyUtil.parse(limit.getText());
                Integer categoryId = target.getSelectedItem() instanceof Category c ? c.id() : null;
                int u = uid();
                return () -> {
                    ctx.budgets().setBudget(u, m, categoryId, amount);
                    return null;
                };
            }

            @Override
            protected void succeeded(Void result) {
                refresh();
            }
        }.open();
    }

    private void delete() {
        BudgetUsage u = table.selected();
        if (u == null) {
            Ui.info(this, "Delete budget", "Select a budget first.");
            return;
        }
        if (!Ui.confirm(this, "Delete budget", "Remove the budget \"" + u.label() + "\" for " + month + "?")) {
            return;
        }
        int userId = uid();
        Ui.background(this, () -> {
            ctx.budgets().deleteBudget(userId, u.budget().id());
            return null;
        }, ignored -> refresh());
    }
}
