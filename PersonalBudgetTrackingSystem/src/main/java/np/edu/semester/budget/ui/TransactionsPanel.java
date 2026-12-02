package np.edu.semester.budget.ui;

import np.edu.semester.budget.AppContext;
import np.edu.semester.budget.model.Category;
import np.edu.semester.budget.model.SaveResult;
import np.edu.semester.budget.model.Transaction;
import np.edu.semester.budget.model.TransactionFilter;
import np.edu.semester.budget.model.TransactionType;
import np.edu.semester.budget.util.MoneyUtil;
import np.edu.semester.budget.util.Validator;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Add, edit, delete, search and filter transactions. */
final class TransactionsPanel extends TabPanel {

    private static final int ROW_LIMIT = 500;
    private static final String ALL_TYPES = "All types";
    private static final String ALL_CATEGORIES = "All categories";

    private record Loaded(List<Category> categories, List<Transaction> rows) {
    }

    private final JTextField from = new JTextField(9);
    private final JTextField to = new JTextField(9);
    private final JComboBox<Object> type = new JComboBox<>(new Object[]{ALL_TYPES, TransactionType.INCOME, TransactionType.EXPENSE});
    private final JComboBox<Object> category = new JComboBox<>();
    private final JTextField search = new JTextField(14);
    private final JLabel status = Ui.muted(" ");
    private final RowTable<Transaction> table = new RowTable<>(List.of(
            RowTable.Column.left("Date", t -> t.date().toString()),
            RowTable.Column.left("Type", t -> t.type().label()),
            RowTable.Column.left("Category", Transaction::categoryName),
            RowTable.Column.right("Amount", t -> MoneyUtil.format(t.amount())),
            RowTable.Column.left("Description", t -> t.description() + (t.isGoalLinked() ? "  (savings goal)" : ""))));

    private List<Category> categories = List.of();
    private boolean updatingCombo;

    TransactionsPanel(AppContext ctx) {
        super(ctx);
        JPanel head = new JPanel(new BorderLayout(0, 8));
        head.add(Ui.title("Transactions"), BorderLayout.NORTH);

        JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        from.setToolTipText("yyyy-MM-dd, leave empty for no start");
        to.setToolTipText("yyyy-MM-dd, leave empty for no end");
        filters.add(new JLabel("From"));
        filters.add(from);
        filters.add(new JLabel("To"));
        filters.add(to);
        filters.add(type);
        filters.add(category);
        filters.add(new JLabel("Search"));
        filters.add(search);
        filters.add(Ui.button("Apply", this::refresh));
        filters.add(Ui.button("Clear", this::clearFilters));
        head.add(filters, BorderLayout.CENTER);
        add(head, BorderLayout.NORTH);

        table.setForegroundRule((t, col) -> col == 3 ? (t.type() == TransactionType.EXPENSE ? Ui.BAD : Ui.GOOD) : null);
        table.setColumnWidths(90, 80, 140, 120, 320);
        add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        buttons.add(Ui.button("Add…", this::add));
        buttons.add(Ui.button("Edit…", this::edit));
        buttons.add(Ui.button("Delete", this::delete));
        bottom.add(buttons, BorderLayout.WEST);
        bottom.add(status, BorderLayout.EAST);
        add(bottom, BorderLayout.SOUTH);

        type.addActionListener(e -> {
            if (!updatingCombo) {
                fillCategoryFilter();
            }
        });
        search.addActionListener(e -> refresh());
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
                ctx.transactions().search(u, filter)), loaded -> {
            categories = loaded.categories();
            fillCategoryFilter();
            table.setRows(loaded.rows());
            int n = loaded.rows().size();
            status.setText(n >= ROW_LIMIT ? "Showing the newest " + ROW_LIMIT + " matches – narrow the filter to see more"
                    : n + " transaction" + (n == 1 ? "" : "s"));
        });
    }

    private TransactionFilter readFilter() {
        LocalDate f = Validator.parseDate(from.getText(), "From date", true);
        LocalDate t = Validator.parseDate(to.getText(), "To date", true);
        TransactionType ty = type.getSelectedItem() instanceof TransactionType tt ? tt : null;
        Integer cat = category.getSelectedItem() instanceof Category c ? c.id() : null;
        return new TransactionFilter(f, t, ty, cat, search.getText(), ROW_LIMIT);
    }

    private void fillCategoryFilter() {
        Object keep = category.getSelectedItem();
        TransactionType ty = type.getSelectedItem() instanceof TransactionType tt ? tt : null;
        updatingCombo = true;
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
        updatingCombo = false;
    }

    private void clearFilters() {
        from.setText("");
        to.setText("");
        search.setText("");
        type.setSelectedIndex(0);
        category.setSelectedIndex(0);
        refresh();
    }

    private void add() {
        new TransactionDialog(this, ctx, uid(), null, activeCategories(), this::saved).open();
    }

    private void edit() {
        Transaction t = table.selected();
        if (t == null) {
            Ui.info(this, "Edit", "Select a transaction first.");
            return;
        }
        new TransactionDialog(this, ctx, uid(), t, activeCategories(), this::saved).open();
    }

    private void delete() {
        Transaction t = table.selected();
        if (t == null) {
            Ui.info(this, "Delete", "Select a transaction first.");
            return;
        }
        if (!Ui.confirm(this, "Delete transaction", "Delete the " + t.type().label().toLowerCase() + " of "
                + MoneyUtil.format(t.amount()) + " on " + t.date() + " (" + t.categoryName() + ")?")) {
            return;
        }
        int u = uid();
        Ui.background(this, () -> {
            ctx.transactions().delete(u, t.id());
            return null;
        }, ignored -> refresh());
    }

    private void saved(SaveResult result) {
        refresh();
        Ui.showAlerts(this, result);
    }

    private List<Category> activeCategories() {
        List<Category> out = new ArrayList<>();
        for (Category c : categories) {
            if (!c.archived()) {
                out.add(c);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ dialog

    private static final class TransactionDialog extends FormDialog<SaveResult> {

        private final AppContext ctx;
        private final int userId;
        private final Transaction existing;
        private final java.util.function.Consumer<SaveResult> onSaved;
        private final List<Category> categories;
        private final JComboBox<TransactionType> type = new JComboBox<>(TransactionType.values());
        private final JComboBox<Category> category = new JComboBox<>();
        private final JTextField amount = new JTextField(14);
        private final JTextField date = new JTextField(14);
        private final JTextField description = new JTextField(22);

        TransactionDialog(Component parent, AppContext ctx, int userId, Transaction existing,
                          List<Category> categories, java.util.function.Consumer<SaveResult> onSaved) {
            super(parent, existing == null ? "Add transaction" : "Edit transaction", "Save");
            this.ctx = ctx;
            this.userId = userId;
            this.existing = existing;
            this.categories = categories;
            this.onSaved = onSaved;

            row("Type", type);
            row("Category", category);
            row("Amount (Rs.)", amount);
            row("Date (yyyy-MM-dd)", date);
            row("Description", description);
            type.addActionListener(e -> fillCategories(null));

            if (existing == null) {
                type.setSelectedItem(TransactionType.EXPENSE);
                date.setText(LocalDate.now(ctx.clock()).toString());
                fillCategories(null);
            } else {
                type.setSelectedItem(existing.type());
                amount.setText(existing.amount().toPlainString());
                date.setText(existing.date().toString());
                description.setText(existing.description());
                fillCategories(existing.categoryId());
            }
        }

        private void fillCategories(Integer select) {
            TransactionType ty = (TransactionType) type.getSelectedItem();
            category.removeAllItems();
            for (Category c : categories) {
                if (c.type() == ty) {
                    category.addItem(c);
                    if (select != null && c.id() == select) {
                        category.setSelectedItem(c);
                    }
                }
            }
        }

        @Override
        protected Supplier<SaveResult> prepare() {
            TransactionType ty = (TransactionType) type.getSelectedItem();
            Category cat = (Category) category.getSelectedItem();
            if (cat == null) {
                throw new np.edu.semester.budget.exception.ValidationException("Choose a category.");
            }
            var amt = MoneyUtil.parse(amount.getText());
            LocalDate d = Validator.parseDate(date.getText(), "Date", false);
            String text = description.getText();
            return existing == null
                    ? () -> ctx.transactions().add(userId, ty, cat.id(), amt, d, text)
                    : () -> ctx.transactions().update(userId, existing.id(), ty, cat.id(), amt, d, text);
        }

        @Override
        protected void succeeded(SaveResult result) {
            onSaved.accept(result);
        }
    }
}
