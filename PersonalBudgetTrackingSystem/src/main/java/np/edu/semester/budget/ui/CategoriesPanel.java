package np.edu.semester.budget.ui;

import np.edu.semester.budget.AppContext;
import np.edu.semester.budget.model.Category;
import np.edu.semester.budget.model.TransactionType;

import javax.swing.JComboBox;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Manage income and expense categories: add, rename, archive, delete, or merge into another category. */
final class CategoriesPanel extends TabPanel {

    private final RowTable<Category> table = new RowTable<>(List.of(
            RowTable.Column.left("Name", Category::name),
            RowTable.Column.left("Type", c -> c.type().label()),
            RowTable.Column.left("Status", c -> c.archived() ? "Archived" : "Active")));
    private List<Category> all = List.of();

    CategoriesPanel(AppContext ctx) {
        super(ctx);
        add(Ui.title("Categories"), BorderLayout.NORTH);
        table.setForegroundRule((c, col) -> c.archived() ? Ui.MUTED : null);
        table.setColumnWidths(260, 110, 110);
        add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        buttons.add(Ui.button("Add…", this::add));
        buttons.add(Ui.button("Rename…", this::rename));
        buttons.add(Ui.button("Archive / Restore", this::toggleArchive));
        buttons.add(Ui.button("Delete", this::delete));
        buttons.add(Ui.button("Merge into…", this::merge));
        JPanel south = new JPanel(new BorderLayout());
        south.add(buttons, BorderLayout.WEST);
        south.add(Ui.muted("A category with records cannot be deleted: archive it, or merge it into another."),
                BorderLayout.SOUTH);
        add(south, BorderLayout.SOUTH);
    }

    @Override
    void refresh() {
        int u = uid();
        Ui.background(this, () -> ctx.categories().list(u, true), list -> {
            all = list;
            table.setRows(list);
        });
    }

    private Category pick() {
        Category c = table.selected();
        if (c == null) {
            Ui.info(this, "Categories", "Select a category first.");
        }
        return c;
    }

    private void add() {
        new FormDialog<Category>(this, "Add category", "Add") {
            private final JTextField name = new JTextField(18);
            private final JComboBox<TransactionType> type = new JComboBox<>(TransactionType.values());

            {
                row("Name", name);
                row("Type", type);
                type.setSelectedItem(TransactionType.EXPENSE);
            }

            @Override
            protected Supplier<Category> prepare() {
                String n = name.getText();
                TransactionType t = (TransactionType) type.getSelectedItem();
                int u = uid();
                return () -> ctx.categories().create(u, n, t);
            }

            @Override
            protected void succeeded(Category result) {
                refresh();
            }
        }.open();
    }

    private void rename() {
        Category c = pick();
        if (c == null) {
            return;
        }
        Object input = JOptionPane.showInputDialog(this, "New name for \"" + c.name() + "\":", "Rename category",
                JOptionPane.PLAIN_MESSAGE, null, null, c.name());
        if (input == null) {
            return;
        }
        int u = uid();
        Ui.background(this, () -> {
            ctx.categories().rename(u, c.id(), input.toString());
            return null;
        }, ignored -> refresh());
    }

    private void toggleArchive() {
        Category c = pick();
        if (c == null) {
            return;
        }
        int u = uid();
        Ui.background(this, () -> {
            ctx.categories().setArchived(u, c.id(), !c.archived());
            return null;
        }, ignored -> refresh());
    }

    private void delete() {
        Category c = pick();
        if (c == null || !Ui.confirm(this, "Delete category", "Delete the category \"" + c.name() + "\"?")) {
            return;
        }
        int u = uid();
        Ui.background(this, () -> {
            ctx.categories().delete(u, c.id());
            return null;
        }, ignored -> refresh());
    }

    private void merge() {
        Category from = pick();
        if (from == null) {
            return;
        }
        List<Category> targets = new ArrayList<>();
        for (Category c : all) {
            if (c.type() == from.type() && c.id() != from.id() && !c.archived()) {
                targets.add(c);
            }
        }
        if (targets.isEmpty()) {
            Ui.info(this, "Merge", "There is no other active " + from.type().label().toLowerCase() + " category to merge into.");
            return;
        }
        Object choice = JOptionPane.showInputDialog(this,
                Ui.wrap("Move every record of \"" + from.name() + "\" to which category? \"" + from.name()
                        + "\" will then be deleted, and any budget set on it removed."),
                "Merge category", JOptionPane.QUESTION_MESSAGE, null, targets.toArray(), targets.get(0));
        if (!(choice instanceof Category to)) {
            return;
        }
        int u = uid();
        Ui.background(this, () -> {
            ctx.categories().reassignAndDelete(u, from.id(), to.id());
            return null;
        }, ignored -> refresh());
    }
}
