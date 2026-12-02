package np.edu.semester.budget.ui;

import np.edu.semester.budget.AppContext;
import np.edu.semester.budget.model.Contribution;
import np.edu.semester.budget.model.GoalProgress;
import np.edu.semester.budget.ui.chart.MeterBar;
import np.edu.semester.budget.util.MoneyUtil;
import np.edu.semester.budget.util.Validator;

import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.table.TableCellRenderer;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Supplier;

/** Savings goals with atomic contributions and a contribution history. */
final class GoalsPanel extends TabPanel {

    private List<GoalProgress> shown = List.of();
    private final RowTable<GoalProgress> table = new RowTable<>(List.of(
            RowTable.Column.left("Goal", p -> p.goal().title()),
            RowTable.Column.right("Target", p -> MoneyUtil.format(p.goal().target())),
            RowTable.Column.right("Saved", p -> MoneyUtil.format(p.goal().current())),
            RowTable.Column.right("Remaining", p -> MoneyUtil.format(p.remaining())),
            RowTable.Column.right("Done", p -> p.percent() + "%"),
            RowTable.Column.left("Target date", p -> p.goal().targetDate() == null ? "–" : p.goal().targetDate().toString()),
            RowTable.Column.left("Progress", p -> p.completed() ? "Goal reached" : "")));

    GoalsPanel(AppContext ctx) {
        super(ctx);
        add(Ui.title("Savings goals"), BorderLayout.NORTH);
        table.setForegroundRule((p, col) -> p.completed() && (col == 4 || col == 6) ? Ui.GOOD : null);
        table.setColumnWidths(180, 110, 110, 110, 70, 100, 170);
        table.getColumnModel().getColumn(6).setCellRenderer((TableCellRenderer) (t, value, sel, focus, row, col) -> {
            if (row >= shown.size()) {
                return new JLabel();
            }
            GoalProgress p = shown.get(row);
            return new MeterBar().set(p.percent(), p.completed() ? Ui.GOOD : new java.awt.Color(0x2E6FBA));
        });
        add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        buttons.add(Ui.button("New goal…", this::create));
        buttons.add(Ui.button("Add contribution…", this::contribute));
        buttons.add(Ui.button("History", this::history));
        buttons.add(Ui.button("Edit…", this::edit));
        buttons.add(Ui.button("Delete", this::delete));
        add(buttons, BorderLayout.SOUTH);
    }

    @Override
    void refresh() {
        int u = uid();
        Ui.background(this, () -> ctx.goals().listProgress(u), list -> {
            shown = list;
            table.setRows(list);
        });
    }

    private GoalProgress pick() {
        GoalProgress p = table.selected();
        if (p == null) {
            Ui.info(this, "Savings goals", "Select a goal first.");
        }
        return p;
    }

    private void create() {
        goalForm(null);
    }

    private void edit() {
        GoalProgress p = pick();
        if (p != null) {
            goalForm(p);
        }
    }

    private void goalForm(GoalProgress existing) {
        new FormDialog<Void>(this, existing == null ? "New savings goal" : "Edit goal", "Save") {
            private final JTextField title = new JTextField(existing == null ? "" : existing.goal().title(), 20);
            private final JTextField target = new JTextField(existing == null ? "" : existing.goal().target().toPlainString(), 14);
            private final JTextField date = new JTextField(existing == null || existing.goal().targetDate() == null
                    ? "" : existing.goal().targetDate().toString(), 14);

            {
                row("Goal", title);
                row("Target amount (Rs.)", target);
                row("Target date (optional)", date);
                note("Date format yyyy-MM-dd.");
            }

            @Override
            protected Supplier<Void> prepare() {
                String t = title.getText();
                BigDecimal amount = MoneyUtil.parse(target.getText());
                LocalDate d = Validator.parseDate(date.getText(), "Target date", true);
                int u = uid();
                return () -> {
                    if (existing == null) {
                        ctx.goals().create(u, t, amount, d);
                    } else {
                        ctx.goals().update(u, existing.goal().id(), t, amount, d);
                    }
                    return null;
                };
            }

            @Override
            protected void succeeded(Void result) {
                refresh();
            }
        }.open();
    }

    private void contribute() {
        GoalProgress p = pick();
        if (p == null) {
            return;
        }
        if (p.completed()) {
            Ui.info(this, "Savings goals", "\"" + p.goal().title() + "\" has already been reached.");
            return;
        }
        new FormDialog<GoalProgress>(this, "Contribute to " + p.goal().title(), "Add") {
            private final JTextField amount = new JTextField(14);
            private final JTextField date = new JTextField(LocalDate.now(ctx.clock()).toString(), 14);
            private final JCheckBox asExpense = new JCheckBox("Also record it as an expense in \"Savings\"", true);

            {
                row("Amount (Rs.)", amount);
                row("Date (yyyy-MM-dd)", date);
                row("", asExpense);
                note("Still needed: " + MoneyUtil.format(p.remaining()) + ". The contribution and the expense are saved together or not at all.");
            }

            @Override
            protected Supplier<GoalProgress> prepare() {
                BigDecimal a = MoneyUtil.parse(amount.getText());
                LocalDate d = Validator.parseDate(date.getText(), "Date", false);
                boolean expense = asExpense.isSelected();
                int u = uid();
                return () -> ctx.goals().contribute(u, p.goal().id(), a, d, expense);
            }

            @Override
            protected void succeeded(GoalProgress result) {
                refresh();
                if (result.completed()) {
                    Ui.info(GoalsPanel.this, "Goal reached", "Congratulations! You reached \"" + result.goal().title() + "\".");
                }
            }
        }.open();
    }

    private void history() {
        GoalProgress p = pick();
        if (p == null) {
            return;
        }
        int u = uid();
        Ui.background(this, () -> ctx.goals().history(u, p.goal().id()), list -> {
            RowTable<Contribution> t = new RowTable<>(List.of(
                    RowTable.Column.left("Date", c -> c.date().toString()),
                    RowTable.Column.right("Amount", c -> MoneyUtil.format(c.amount()))));
            t.setRows(list);
            JScrollPane scroll = new JScrollPane(t);
            scroll.setPreferredSize(new java.awt.Dimension(320, 220));
            javax.swing.JOptionPane.showMessageDialog(this, scroll, "Contributions to " + p.goal().title(),
                    javax.swing.JOptionPane.PLAIN_MESSAGE);
        });
    }

    private void delete() {
        GoalProgress p = pick();
        if (p == null || !Ui.confirm(this, "Delete goal", "Delete \"" + p.goal().title() + "\" and its contribution "
                + "history? Expenses already recorded for it stay in your transactions.")) {
            return;
        }
        int u = uid();
        Ui.background(this, () -> {
            ctx.goals().delete(u, p.goal().id());
            return null;
        }, ignored -> refresh());
    }
}
