package np.edu.semester.budget.ui;

import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.Color;
import java.awt.Component;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;

/** A read-only table that shows a list of objects, one column per text function. */
public final class RowTable<T> extends JTable {

    public record Column<T>(String title, Function<T, String> text, boolean right) {
        public static <T> Column<T> left(String title, Function<T, String> text) {
            return new Column<>(title, text, false);
        }

        public static <T> Column<T> right(String title, Function<T, String> text) {
            return new Column<>(title, text, true);
        }
    }

    private final List<Column<T>> columns;
    private List<T> rows = new ArrayList<>();
    private BiFunction<T, Integer, Color> colors = (row, col) -> null;

    public RowTable(List<Column<T>> columns) {
        this.columns = columns;
        setModel(new AbstractTableModel() {
            @Override
            public int getRowCount() {
                return rows.size();
            }

            @Override
            public int getColumnCount() {
                return RowTable.this.columns.size();
            }

            @Override
            public String getColumnName(int c) {
                return RowTable.this.columns.get(c).title();
            }

            @Override
            public Object getValueAt(int r, int c) {
                return RowTable.this.columns.get(c).text().apply(rows.get(r));
            }
        });
        setRowHeight(26);
        setFillsViewportHeight(true);
        setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        getTableHeader().setReorderingAllowed(false);
        setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                           boolean focus, int row, int col) {
                super.getTableCellRendererComponent(table, value, selected, focus, row, col);
                setHorizontalAlignment(columns.get(col).right() ? RIGHT : LEFT);
                if (!selected) {
                    Color c = colors.apply(rows.get(row), col);
                    setForeground(c != null ? c : table.getForeground());
                }
                return this;
            }
        });
    }

    public void setRows(List<T> newRows) {
        int keep = getSelectedRow();
        this.rows = new ArrayList<>(newRows);
        ((AbstractTableModel) getModel()).fireTableDataChanged();
        if (keep >= 0 && keep < rows.size()) {
            setRowSelectionInterval(keep, keep);
        }
    }

    public void setForegroundRule(BiFunction<T, Integer, Color> rule) {
        this.colors = rule;
    }

    /** The selected row object, or null when nothing is selected. */
    public T selected() {
        int r = getSelectedRow();
        return r < 0 || r >= rows.size() ? null : rows.get(r);
    }

    public void setColumnWidths(int... widths) {
        for (int i = 0; i < widths.length && i < getColumnCount(); i++) {
            getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }
    }
}
