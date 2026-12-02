package np.edu.semester.budget.ui;

import np.edu.semester.budget.AppContext;
import np.edu.semester.budget.model.Category;
import np.edu.semester.budget.model.Frequency;
import np.edu.semester.budget.model.RecurringTransaction;
import np.edu.semester.budget.model.TransactionType;
import np.edu.semester.budget.util.MoneyUtil;
import np.edu.semester.budget.util.Validator;

import javax.swing.JComboBox;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Supplier;

/** Salary, rent and subscriptions. Due items are created automatically at login and on demand here. */
final class RecurringPanel extends TabPanel {

    private final RowTable<RecurringTransaction> table = new RowTable<>(List.of(
            RowTable.Column.left("Description", r -> r.description().isEmpty() ? r.categoryName() : r.description()),
            RowTable.Column.left("Type", r -> r.type().label()),
            RowTable.Column.left("Category", RecurringTransaction::categoryName),
            RowTable.Column.right("Amount", r -> MoneyUtil.format(r.amount())),
            RowTable.Column.left("Repeats", r -> r.frequency().toString()),
            RowTable.Column.left("Next due", r -> r.nextDueDate().toString()),
            RowTable.Column.left("Status", r -> r.active() ? "Active" : "Paused")));

    RecurringPanel(AppContext ctx) {
        super(ctx);
        add(Ui.title("Recurring transactions"), BorderLayout.NORTH);
        table.setForegroundRule((r, col) -> r.active() ? null : Ui.MUTED);
        table.setColumnWidths(180, 80, 130, 110, 80, 100, 80);
        add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel south = new JPanel(new BorderLayout());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        buttons.add(Ui.button("Add…", this::add));
        buttons.add(Ui.button("Pause / Resume", this::toggle));
        buttons.add(Ui.button("Delete", this::delete));
        buttons.add(Ui.button("Create due entries now", this::runNow));
        south.add(buttons, BorderLayout.WEST);
        south.add(Ui.muted("Entries that fell due while you were away are created at your next login."), BorderLayout.SOUTH);
        add(south, BorderLayout.SOUTH);
    }

    @Override
    void refresh() {
        int u = uid();
        Ui.background(this, () -> ctx.recurring().list(u), table::setRows);
    }

    private RecurringTransaction pick() {
        RecurringTransaction r = table.selected();
        if (r == null) {
            Ui.info(this, "Recurring", "Select an item first.");
        }
        return r;
    }

    private void add() {
        int u = uid();
        Ui.background(this, () -> ctx.categories().list(u, false), categories -> new FormDialog<Void>(this,
                "Add recurring transaction", "Save") {
            private final JComboBox<TransactionType> type = new JComboBox<>(TransactionType.values());
            private final JComboBox<Category> category = new JComboBox<>();
            private final JTextField amount = new JTextField(14);
            private final JComboBox<Frequency> frequency = new JComboBox<>(Frequency.values());
            private final JTextField start = new JTextField(LocalDate.now(ctx.clock()).toString(), 14);
            private final JTextField description = new JTextField(20);

            {
                row("Type", type);
                row("Category", category);
                row("Amount (Rs.)", amount);
                row("Repeats", frequency);
                row("First date (yyyy-MM-dd)", start);
                row("Description", description);
                type.addActionListener(e -> fill());
                type.setSelectedItem(TransactionType.EXPENSE);
                fill();
            }

            private void fill() {
                category.removeAllItems();
                for (Category c : categories) {
                    if (c.type() == type.getSelectedItem()) {
                        category.addItem(c);
                    }
                }
            }

            @Override
            protected Supplier<Void> prepare() {
                Category c = (Category) category.getSelectedItem();
                if (c == null) {
                    throw new np.edu.semester.budget.exception.ValidationException("Choose a category.");
                }
                TransactionType ty = (TransactionType) type.getSelectedItem();
                BigDecimal a = MoneyUtil.parse(amount.getText());
                Frequency f = (Frequency) frequency.getSelectedItem();
                LocalDate d = Validator.parseDate(start.getText(), "First date", false);
                String text = description.getText();
                return () -> {
                    ctx.recurring().create(u, ty, c.id(), a, text, f, d);
                    return null;
                };
            }

            @Override
            protected void succeeded(Void result) {
                refresh();
            }
        }.open());
    }

    private void toggle() {
        RecurringTransaction r = pick();
        if (r == null) {
            return;
        }
        int u = uid();
        Ui.background(this, () -> {
            ctx.recurring().setActive(u, r.id(), !r.active());
            return null;
        }, ignored -> refresh());
    }

    private void delete() {
        RecurringTransaction r = pick();
        if (r == null || !Ui.confirm(this, "Delete", "Delete this recurring item? Entries already created are kept.")) {
            return;
        }
        int u = uid();
        Ui.background(this, () -> {
            ctx.recurring().delete(u, r.id());
            return null;
        }, ignored -> refresh());
    }

    private void runNow() {
        int u = uid();
        Ui.background(this, () -> ctx.recurring().processDue(u), n -> {
            Ui.info(this, "Recurring", n == 0 ? "Nothing is due." : n + " transaction" + (n == 1 ? "" : "s") + " created.");
            refresh();
        });
    }
}
